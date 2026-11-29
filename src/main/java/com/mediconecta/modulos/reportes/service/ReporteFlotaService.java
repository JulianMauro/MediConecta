package com.mediconecta.modulos.reportes.service;

import static com.mediconecta.modulos.reportes.service.Armado.contar;
import static com.mediconecta.modulos.reportes.service.Armado.fila;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mediconecta.modulos.flota.entity.EstadoBicicleta;
import com.mediconecta.modulos.reportes.dto.FilaRanking;
import com.mediconecta.modulos.reportes.dto.PuntoSerie;
import com.mediconecta.modulos.reportes.dto.ReporteResponse;
import com.mediconecta.modulos.reportes.dto.ViajeFila;
import com.mediconecta.modulos.reportes.repository.ReporteNegocioRepository;
import com.mediconecta.modulos.reportes.repository.ReporteNegocioRepository.BiciFila;
import com.mediconecta.modulos.reportes.repository.ReporteNegocioRepository.MovimientoFila;
import com.mediconecta.modulos.reportes.repository.ReporteNegocioRepository.TicketFila;
import com.mediconecta.modulos.reportes.repository.ReporteRepository;
import com.mediconecta.modulos.reportes.repository.ReporteRepository.OcupacionEstacion;
import com.mediconecta.modulos.tickets.entity.CategoriaTicket;

/** Reporte de flota e infraestructura: en que estado estan las bicis y las estaciones. */
@Service
@Transactional(readOnly = true)
public class ReporteFlotaService {

	/** Una bici que no sale de una estacion hace mas de esto se considera parada. */
	static final int DIAS_PARADA = 14;
	private static final int TOP = 10;

	private final ReporteRepository repositorio;
	private final ReporteNegocioRepository negocio;

	public ReporteFlotaService(ReporteRepository repositorio, ReporteNegocioRepository negocio) {
		this.repositorio = repositorio;
		this.negocio = negocio;
	}

	public ReporteResponse flota(RangoFechas rango, boolean comparar, boolean incluirPrueba) {
		Instant ahora = Instant.now();
		return Armado.armar(rango, comparar, r -> calcular(r, ahora, incluirPrueba));
	}

	Armado.Calculo calcular(RangoFechas rango, Instant ahora, boolean incluirPrueba) {
		Instant desde = rango.desdeInstante();
		Instant hasta = rango.hastaInstante();

		List<BiciFila> bicis = negocio.bicicletasConUltimoViaje();
		Map<Long, String> codigos = bicis.stream().collect(Collectors.toMap(BiciFila::id, BiciFila::codigo));
		List<ViajeFila> viajes = repositorio.viajesEntre(desde, hasta, incluirPrueba);
		Map<Long, Long> viajesPorBici = viajes.stream()
				.collect(Collectors.groupingBy(ViajeFila::bicicletaId, Collectors.counting()));
		List<BiciFila> paradas = bicis.stream().filter(b -> parada(b, ahora)).toList();
		List<MovimientoFila> movimientos = negocio.movimientosEntre(desde, hasta);
		List<TicketFila> fallas = negocio.ticketsDelRango(desde, hasta, incluirPrueba).stream()
				.filter(t -> t.categoria() == CategoriaTicket.BICICLETA && t.bicicletaId() != null
						&& Armado.dentro(t.fechaCreacion(), desde, hasta))
				.toList();
		List<OcupacionEstacion> estaciones = repositorio.ocupacionPorEstacion();

		Map<String, Double> valores = new LinkedHashMap<>();
		valores.put("bicicletas", (double) bicis.size());
		valores.put("bicicletasConViajes", (double) viajesPorBici.size());
		valores.put("bicicletasSinViajes", (double) bicis.stream().filter(b -> !viajesPorBici.containsKey(b.id())).count());
		valores.put("bicicletasParadas", (double) paradas.size());
		valores.put("fallasReportadas", (double) fallas.size());
		valores.put("movimientos", (double) movimientos.size());
		valores.put("bicisMovidas", (double) movimientos.stream().mapToLong(MovimientoFila::bicis).sum());
		valores.put("docksMarcadosFueraServicio", (double) negocio.accionesFueraServicio(desde, hasta));
		valores.put("docksFueraServicio", (double) estaciones.stream().mapToLong(OcupacionEstacion::fueraServicio).sum());

		Map<String, List<PuntoSerie>> series = new LinkedHashMap<>();
		series.put("movimientos", contar(rango, movimientos, MovimientoFila::fecha));
		series.put("bicisMovidas", Armado.sumar(rango, movimientos, MovimientoFila::fecha,
				m -> BigDecimal.valueOf(m.bicis())));

		Map<String, List<FilaRanking>> rankings = new LinkedHashMap<>();
		rankings.put("bicisPorEstado", repositorio.bicicletasPorEstado().entrySet().stream()
				.map(e -> fila(null, e.getKey().name(), e.getValue())).toList());
		rankings.put("usoPorBici", viajesPorBici.entrySet().stream()
				.sorted(Map.Entry.<Long, Long>comparingByValue().reversed())
				.limit(TOP)
				.map(e -> fila(e.getKey(), codigos.get(e.getKey()), e.getValue())).toList());
		rankings.put("biciSinViajes", bicis.stream().filter(b -> !viajesPorBici.containsKey(b.id()))
				.map(b -> fila(b.id(), b.codigo() + " (" + b.estado() + ")", 0)).toList());
		rankings.put("biciParadas", paradas.stream()
				.map(b -> new FilaRanking(b.id(), b.codigo() + " (" + b.estado() + ")", diasSinViajar(b, ahora)))
				.sorted(Comparator.comparing(FilaRanking::valor, Comparator.nullsFirst(Comparator.reverseOrder())))
				.toList());
		rankings.put("fallasPorBici", fallas.stream()
				.collect(Collectors.groupingBy(TicketFila::bicicletaCodigo, Collectors.counting())).entrySet().stream()
				.sorted(Map.Entry.<String, Long>comparingByValue().reversed())
				.map(e -> fila(null, e.getKey(), e.getValue())).toList());
		rankings.put("ocupacionPorEstacion", estaciones.stream()
				.map(e -> fila(e.id(), e.nombre(), porcentajeOcupacion(e))).toList());
		rankings.put("docksFueraServicioPorEstacion", estaciones.stream().filter(e -> e.fueraServicio() > 0)
				.map(e -> fila(e.id(), e.nombre(), e.fueraServicio())).toList());
		rankings.put("stockPorAlmacen", negocio.stockPorAlmacen().stream()
				.map(c -> fila(c.id(), c.etiqueta(), c.cantidad())).toList());

		Set<String> puntuales = Set.of("bicicletas", "bicicletasParadas", "docksFueraServicio");
		return new Armado.Calculo(valores, puntuales, series, rankings);
	}

	/** Parada = no esta en un almacen (no es stock guardado) y no viajo hace mas de DIAS_PARADA dias. */
	private static boolean parada(BiciFila b, Instant ahora) {
		if (b.enAlmacen() || EstadoBicicleta.valueOf(b.estado()) == EstadoBicicleta.DESACTIVADA) {
			return false;
		}
		return b.ultimoViaje() == null || b.ultimoViaje().isBefore(ahora.minus(Duration.ofDays(DIAS_PARADA)));
	}

	/** Dias desde el ultimo viaje, o null si la bici nunca viajo. */
	private static BigDecimal diasSinViajar(BiciFila b, Instant ahora) {
		return b.ultimoViaje() == null ? null : BigDecimal.valueOf(Duration.between(b.ultimoViaje(), ahora).toDays());
	}

	private static long porcentajeOcupacion(OcupacionEstacion e) {
		long total = e.ocupados() + e.libres() + e.fueraServicio();
		return total == 0 ? 0 : Math.round(100.0 * e.ocupados() / total);
	}
}
