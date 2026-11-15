package com.mediconecta.modulos.operacion.service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.mediconecta.modulos.almacen.entity.Almacen;
import com.mediconecta.modulos.almacen.repository.AlmacenRepository;
import com.mediconecta.modulos.auditoria.service.AuditoriaService;
import com.mediconecta.modulos.estacion.entity.Anclaje;
import com.mediconecta.modulos.estacion.entity.EstadoDock;
import com.mediconecta.modulos.estacion.entity.Estacion;
import com.mediconecta.modulos.estacion.repository.AnclajeRepository;
import com.mediconecta.modulos.estacion.repository.EstacionRepository;
import com.mediconecta.modulos.flota.entity.Bicicleta;
import com.mediconecta.modulos.flota.entity.EstadoBicicleta;
import com.mediconecta.modulos.flota.repository.BicicletaRepository;
import com.mediconecta.modulos.logistica.dto.MovimientoBicisRequest;
import com.mediconecta.modulos.logistica.service.MovimientoBicisService;
import com.mediconecta.modulos.operacion.dto.OperacionDto.AplicarRebalanceoRequest;
import com.mediconecta.modulos.operacion.dto.OperacionDto.BiciEnAlmacen;
import com.mediconecta.modulos.operacion.dto.OperacionDto.EstadoEstacion;
import com.mediconecta.modulos.operacion.dto.OperacionDto.Inconsistencia;
import com.mediconecta.modulos.operacion.dto.OperacionDto.InventarioAlmacen;
import com.mediconecta.modulos.operacion.dto.OperacionDto.RebalanceoResponse;
import com.mediconecta.modulos.operacion.dto.OperacionDto.SugerenciaRebalanceo;
import com.mediconecta.modulos.viaje.entity.Viaje;
import com.mediconecta.modulos.viaje.repository.ViajeRepository;

/**
 * Tableros de operacion de la flota: que estaciones estan llenas o vacias y como
 * equilibrarlas, que hay en cada almacen y desde cuando, y que no cuadra en los datos.
 */
@Service
public class OperacionFlotaService {

	/** Desde esta ocupacion una estacion se considera llena (sobran bicis); hasta esta, vacia (faltan). */
	static final double UMBRAL_LLENA = 0.70;
	static final double UMBRAL_VACIA = 0.30;
	/** A donde se apunta al rebalancear: la mitad de los docks con bici. */
	static final double OBJETIVO = 0.50;

	private final EstacionRepository estacionRepository;
	private final AnclajeRepository anclajeRepository;
	private final BicicletaRepository bicicletaRepository;
	private final AlmacenRepository almacenRepository;
	private final ViajeRepository viajeRepository;
	private final MovimientoBicisService movimientoBicisService;
	private final AuditoriaService auditoriaService;
	private final long viajeAbiertoHoras;

	public OperacionFlotaService(EstacionRepository estacionRepository, AnclajeRepository anclajeRepository,
			BicicletaRepository bicicletaRepository, AlmacenRepository almacenRepository,
			ViajeRepository viajeRepository, MovimientoBicisService movimientoBicisService,
			AuditoriaService auditoriaService,
			@Value("${app.reportes.alerta.viaje-abierto-horas:3}") long viajeAbiertoHoras) {
		this.estacionRepository = estacionRepository;
		this.anclajeRepository = anclajeRepository;
		this.bicicletaRepository = bicicletaRepository;
		this.almacenRepository = almacenRepository;
		this.viajeRepository = viajeRepository;
		this.movimientoBicisService = movimientoBicisService;
		this.auditoriaService = auditoriaService;
		this.viajeAbiertoHoras = viajeAbiertoHoras;
	}

	// ---------------------------------------------------------------- rebalanceo

	@Transactional(readOnly = true)
	public RebalanceoResponse rebalanceo() {
		List<Estacion> estaciones = estacionRepository.findAll().stream().filter(Estacion::isActiva).toList();
		Map<Long, List<Anclaje>> docksPorEstacion = new HashMap<>();
		for (Anclaje a : anclajeRepository.findAllConEstacion()) {
			docksPorEstacion.computeIfAbsent(a.getEstacion().getId(), k -> new ArrayList<>()).add(a);
		}
		Map<Long, List<Bicicleta>> bicisPorEstacion = new HashMap<>();
		for (Bicicleta b : bicicletaRepository.findAllConUbicacion()) {
			if (b.getAnclaje() != null && b.getEstado() == EstadoBicicleta.DISPONIBLE) {
				bicisPorEstacion.computeIfAbsent(b.getAnclaje().getEstacion().getId(), k -> new ArrayList<>()).add(b);
			}
		}

		List<EstadoEstacion> estados = new ArrayList<>();
		List<Nodo> sobran = new ArrayList<>();
		List<Nodo> faltan = new ArrayList<>();
		for (Estacion e : estaciones) {
			List<Anclaje> docks = docksPorEstacion.getOrDefault(e.getId(), List.of());
			List<Bicicleta> bicis = bicisPorEstacion.getOrDefault(e.getId(), List.of());
			int operativos = (int) docks.stream().filter(d -> d.getEstado() != EstadoDock.FUERA_SERVICIO).count();
			int libres = (int) docks.stream().filter(d -> d.getEstado() == EstadoDock.LIBRE).count();
			double ocupacion = operativos == 0 ? 0 : (double) bicis.size() / operativos;
			String situacion = operativos == 0 ? "EQUILIBRADA"
					: ocupacion >= UMBRAL_LLENA ? "LLENA" : ocupacion <= UMBRAL_VACIA ? "VACIA" : "EQUILIBRADA";
			estados.add(new EstadoEstacion(e.getId(), e.getNombre(), operativos, libres, bicis.size(),
					Math.round(ocupacion * 100) / 100.0, situacion));

			int ideal = (int) Math.round(operativos * OBJETIVO);
			if ("LLENA".equals(situacion) && bicis.size() - ideal >= 1) {
				sobran.add(new Nodo(e, bicis.size() - ideal, new ArrayList<>(bicis)));
			} else if ("VACIA".equals(situacion) && ideal - bicis.size() >= 1) {
				faltan.add(new Nodo(e, Math.min(ideal - bicis.size(), libres), List.of()));
			}
		}

		sobran.sort(Comparator.comparingInt((Nodo n) -> n.cantidad).reversed());
		faltan.sort(Comparator.comparingInt((Nodo n) -> n.cantidad).reversed());

		List<SugerenciaRebalanceo> sugerencias = new ArrayList<>();
		for (Nodo destino : faltan) {
			int pendiente = destino.cantidad;
			for (Nodo origen : sobran) {
				if (pendiente <= 0) {
					break;
				}
				int mover = Math.min(pendiente, origen.cantidad);
				if (mover <= 0) {
					continue;
				}
				List<Bicicleta> elegidas = new ArrayList<>(origen.bicis.subList(0, mover));
				origen.bicis.subList(0, mover).clear();
				origen.cantidad -= mover;
				pendiente -= mover;
				sugerencias.add(new SugerenciaRebalanceo(origen.estacion.getId(), origen.estacion.getNombre(),
						destino.estacion.getId(), destino.estacion.getNombre(), mover,
						elegidas.stream().map(Bicicleta::getId).toList(),
						elegidas.stream().map(Bicicleta::getCodigo).toList(),
						origen.estacion.getNombre() + " tiene de sobra y " + destino.estacion.getNombre()
								+ " se está quedando sin bicis"));
			}
		}
		return new RebalanceoResponse(estados, sugerencias);
	}

	/** "Armar el movimiento con un clic": reusa el traslado en lote, asi queda registrado igual que uno manual. */
	@Transactional
	public Long aplicarRebalanceo(Long adminId, AplicarRebalanceoRequest request) {
		if (request.origenEstacionId().equals(request.destinoEstacionId())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "el origen y el destino son la misma estación");
		}
		var movimiento = movimientoBicisService.registrar(adminId, new MovimientoBicisRequest(
				request.origenEstacionId(), null, request.destinoEstacionId(), null, request.bicicletaIds()));
		auditoriaService.registrar(adminId, "REBALANCEAR", "ESTACION", request.origenEstacionId(),
				request.bicicletaIds().size() + " bici(s) de la estación " + request.origenEstacionId()
						+ " a la " + request.destinoEstacionId() + " (movimiento #" + movimiento.id() + ")");
		return movimiento.id();
	}

	private static final class Nodo {
		final Estacion estacion;
		int cantidad;
		final List<Bicicleta> bicis;

		Nodo(Estacion estacion, int cantidad, List<Bicicleta> bicis) {
			this.estacion = estacion;
			this.cantidad = cantidad;
			this.bicis = bicis;
		}
	}

	// ---------------------------------------------------------------- inventario

	@Transactional(readOnly = true)
	public List<InventarioAlmacen> inventario() {
		Map<Long, List<Bicicleta>> porAlmacen = new HashMap<>();
		for (Bicicleta b : bicicletaRepository.findAllConUbicacion()) {
			if (b.getAlmacen() != null) {
				porAlmacen.computeIfAbsent(b.getAlmacen().getId(), k -> new ArrayList<>()).add(b);
			}
		}
		Instant ahora = Instant.now();
		return almacenRepository.findAll().stream().map(a -> {
			List<BiciEnAlmacen> bicis = porAlmacen.getOrDefault(a.getId(), List.of()).stream()
					.map(b -> new BiciEnAlmacen(b.getId(), b.getCodigo(), b.getEstado(), b.getUbicacionDesde(),
							b.getUbicacionDesde() == null ? null
									: Duration.between(b.getUbicacionDesde(), ahora).toDays()))
					.sorted(Comparator.comparing(BiciEnAlmacen::codigo))
					.toList();
			return new InventarioAlmacen(a.getId(), a.getNombre(), a.getCapacidad(), bicis.size(), bicis);
		}).toList();
	}

	// ---------------------------------------------------------------- inconsistencias

	@Transactional(readOnly = true)
	public List<Inconsistencia> inconsistencias() {
		List<Inconsistencia> lista = new ArrayList<>();

		for (Bicicleta b : bicicletaRepository.enViajeSinViajeAbierto()) {
			lista.add(new Inconsistencia("BICI_EN_VIAJE_SIN_VIAJE", "ALTA", "BICICLETA", b.getId(),
					"La bici " + b.getCodigo() + " figura EN_VIAJE pero no hay ningún viaje abierto con ella: "
							+ "no está en ningún dock ni la tiene nadie.",
					"BICI_A_ALMACEN"));
		}

		Instant limite = Instant.now().minus(Duration.ofHours(viajeAbiertoHoras));
		for (Viaje v : viajeRepository.abiertosDesde(limite)) {
			long horas = Duration.between(v.getFechaInicio(), Instant.now()).toHours();
			lista.add(new Inconsistencia("VIAJE_ABIERTO_HACE_HORAS", horas >= 24 ? "ALTA" : "MEDIA", "VIAJE", v.getId(),
					"El viaje #" + v.getId() + " de " + v.getUsuario().getEmail() + " con la bici "
							+ v.getBicicleta().getCodigo() + " sigue abierto hace " + horas + " h (umbral: "
							+ viajeAbiertoHoras + " h).",
					"CERRAR_VIAJE"));
		}

		for (Anclaje a : anclajeRepository.ocupadosSinBicicleta()) {
			lista.add(new Inconsistencia("DOCK_OCUPADO_SIN_BICI", "MEDIA", "ANCLAJE", a.getId(),
					"El dock " + a.getNumero() + " de " + a.getEstacion().getNombre()
							+ " figura OCUPADO pero no tiene ninguna bici asignada.",
					"LIBERAR_ANCLAJE"));
		}

		for (Bicicleta b : bicicletaRepository.ancladasEnDockNoOcupado()) {
			lista.add(new Inconsistencia("BICI_ANCLADA_EN_DOCK_LIBRE", "MEDIA", "BICICLETA", b.getId(),
					"La bici " + b.getCodigo() + " está asignada al dock " + b.getAnclaje().getNumero() + " de "
							+ b.getAnclaje().getEstacion().getNombre() + ", que figura " + b.getAnclaje().getEstado() + ".",
					null));
		}

		for (Bicicleta b : bicicletaRepository.disponiblesSinAnclaje()) {
			lista.add(new Inconsistencia("BICI_DISPONIBLE_SIN_ANCLAJE", "MEDIA", "BICICLETA", b.getId(),
					"La bici " + b.getCodigo() + " figura DISPONIBLE pero no está en ningún dock: nadie puede retirarla.",
					"BICI_A_ALMACEN"));
		}
		return lista;
	}

	/** Corrige un dock que quedo ocupado sin bici. */
	@Transactional
	public void liberarAnclaje(Long adminId, Long anclajeId) {
		Anclaje anclaje = anclajeRepository.findParaOcupar(anclajeId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "anclaje no encontrado"));
		boolean sinBici = anclajeRepository.ocupadosSinBicicleta().stream().anyMatch(a -> a.getId().equals(anclajeId));
		if (!sinBici) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"el dock ya no es una inconsistencia: está libre o tiene una bici");
		}
		anclaje.liberar();
		auditoriaService.registrar(adminId, "LIBERAR_ANCLAJE", "ANCLAJE", anclajeId,
				"Dock " + anclaje.getNumero() + " liberado (figuraba ocupado sin bici)");
	}

	/** Corrige una bici perdida (EN_VIAJE sin viaje o DISPONIBLE sin dock): vuelve a un almacen, desactivada, para revisarla. */
	@Transactional
	public void biciAAlmacen(Long adminId, Long bicicletaId, Long almacenId) {
		Bicicleta bicicleta = bicicletaRepository.findById(bicicletaId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "bicicleta no encontrada"));
		Almacen almacen = almacenRepository.findById(almacenId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "almacen no encontrado"));

		boolean perdida = bicicletaRepository.enViajeSinViajeAbierto().stream().anyMatch(b -> b.getId().equals(bicicletaId))
				|| bicicletaRepository.disponiblesSinAnclaje().stream().anyMatch(b -> b.getId().equals(bicicletaId));
		if (!perdida) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "la bici ya no es una inconsistencia");
		}
		bicicleta.moverAAlmacen(almacen, EstadoBicicleta.DESACTIVADA);
		auditoriaService.registrar(adminId, "BICI_A_ALMACEN", "BICICLETA", bicicletaId,
				bicicleta.getCodigo() + " devuelta al almacén " + almacen.getNombre() + " (estaba perdida)");
	}
}
