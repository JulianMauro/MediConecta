package com.mediconecta.modulos.mantenimiento.service;

import java.time.Instant;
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
import com.mediconecta.modulos.flota.entity.Bicicleta;
import com.mediconecta.modulos.flota.entity.EstadoBicicleta;
import com.mediconecta.modulos.flota.repository.BicicletaRepository;
import com.mediconecta.modulos.mantenimiento.dto.AbrirOrdenRequest;
import com.mediconecta.modulos.mantenimiento.dto.CerrarOrdenRequest;
import com.mediconecta.modulos.mantenimiento.dto.OrdenReparacionResponse;
import com.mediconecta.modulos.mantenimiento.dto.ServicePendienteResponse;
import com.mediconecta.modulos.mantenimiento.entity.EstadoOrden;
import com.mediconecta.modulos.mantenimiento.entity.OrdenReparacion;
import com.mediconecta.modulos.mantenimiento.repository.OrdenReparacionRepository;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;

/**
 * Taller: ordenes de reparacion, historial por bici y service preventivo cada X viajes.
 *
 * El estado EN_REPARACION de la bici ya existia (se podia poner a mano desde el almacen);
 * esto lo ata a una orden con motivo, quien la abrio, que se hizo y cuanto costo.
 */
@Service
public class MantenimientoService {

	private final OrdenReparacionRepository ordenRepository;
	private final BicicletaRepository bicicletaRepository;
	private final AlmacenRepository almacenRepository;
	private final UsuarioRepository usuarioRepository;
	private final AuditoriaService auditoriaService;
	private final long viajesPorService;

	public MantenimientoService(OrdenReparacionRepository ordenRepository, BicicletaRepository bicicletaRepository,
			AlmacenRepository almacenRepository, UsuarioRepository usuarioRepository,
			AuditoriaService auditoriaService,
			@Value("${app.mantenimiento.viajes-por-service:50}") long viajesPorService) {
		this.ordenRepository = ordenRepository;
		this.bicicletaRepository = bicicletaRepository;
		this.almacenRepository = almacenRepository;
		this.usuarioRepository = usuarioRepository;
		this.auditoriaService = auditoriaService;
		this.viajesPorService = viajesPorService;
	}

	@Transactional
	public OrdenReparacionResponse abrir(Long adminId, AbrirOrdenRequest request) {
		Usuario admin = admin(adminId);
		Bicicleta bicicleta = bicicletaRepository.findById(request.bicicletaId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "bicicleta no encontrada"));

		if (bicicleta.getEstado() == EstadoBicicleta.EN_VIAJE) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"la bicicleta " + bicicleta.getCodigo() + " esta en un viaje: esperá a que la devuelvan");
		}
		if (ordenRepository.existsByBicicletaIdAndEstado(bicicleta.getId(), EstadoOrden.ABIERTA)) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"la bicicleta " + bicicleta.getCodigo() + " ya tiene una orden abierta");
		}

		Almacen destino = bicicleta.getAlmacen();
		if (bicicleta.getAnclaje() != null) {
			// Sale de la calle: se libera el anclaje y va al taller (un almacen).
			if (request.almacenId() == null) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
						"la bicicleta esta en una estacion: indicá a qué almacén se lleva");
			}
			destino = almacenRepository.findById(request.almacenId())
					.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "almacen no encontrado"));
			Anclaje anclaje = bicicleta.getAnclaje();
			anclaje.liberar();
		}
		bicicleta.moverAAlmacen(destino, EstadoBicicleta.EN_REPARACION);

		OrdenReparacion orden = ordenRepository
				.save(new OrdenReparacion(bicicleta, request.tipo(), request.motivo().trim(), admin));
		auditoriaService.registrar(adminId, "ABRIR_ORDEN", "BICICLETA", bicicleta.getId(),
				"Orden #" + orden.getId() + " (" + request.tipo() + ") para " + bicicleta.getCodigo() + " en "
						+ destino.getNombre(),
				request.motivo());
		return OrdenReparacionResponse.desde(orden);
	}

	@Transactional
	public OrdenReparacionResponse cerrar(Long adminId, Long ordenId, CerrarOrdenRequest request) {
		Usuario admin = admin(adminId);
		OrdenReparacion orden = ordenRepository.findById(ordenId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "orden no encontrada"));
		if (orden.getEstado() == EstadoOrden.CERRADA) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "la orden ya esta cerrada");
		}

		orden.cerrar(admin, request.resolucion().trim(), request.costo());
		Bicicleta bicicleta = orden.getBicicleta();
		// Vuelve del taller lista para salir, pero desactivada: un admin la despliega con un movimiento.
		if (bicicleta.getAlmacen() != null && bicicleta.getEstado() == EstadoBicicleta.EN_REPARACION) {
			bicicleta.moverAAlmacen(bicicleta.getAlmacen(), EstadoBicicleta.DESACTIVADA);
		}
		auditoriaService.registrar(adminId, "CERRAR_ORDEN", "BICICLETA", bicicleta.getId(),
				"Orden #" + orden.getId() + " cerrada para " + bicicleta.getCodigo(), request.resolucion());
		return OrdenReparacionResponse.desde(orden);
	}

	@Transactional(readOnly = true)
	public List<OrdenReparacionResponse> listar(EstadoOrden estado) {
		return ordenRepository.listar(estado).stream().map(OrdenReparacionResponse::desde).toList();
	}

	@Transactional(readOnly = true)
	public List<OrdenReparacionResponse> historial(Long bicicletaId) {
		if (!bicicletaRepository.existsById(bicicletaId)) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "bicicleta no encontrada");
		}
		return ordenRepository.findByBicicletaIdOrderByFechaAperturaDesc(bicicletaId).stream()
				.map(OrdenReparacionResponse::desde).toList();
	}

	/** Bicis que alcanzaron el umbral de viajes desde su ultimo service (o desde siempre) y no estan ya en taller. */
	@Transactional(readOnly = true)
	public List<ServicePendienteResponse> serviceVencidos() {
		Map<Long, Instant> ultimoCierre = new HashMap<>();
		for (Object[] fila : ordenRepository.ultimoCierrePorBicicleta()) {
			ultimoCierre.put((Long) fila[0], (Instant) fila[1]);
		}
		return bicicletaRepository.findAll().stream()
				.filter(b -> !ordenRepository.existsByBicicletaIdAndEstado(b.getId(), EstadoOrden.ABIERTA))
				.map(b -> {
					Instant desde = ultimoCierre.get(b.getId());
					long viajes = ordenRepository.contarViajesTerminados(b.getId(), desde != null ? desde : Instant.EPOCH);
					return new ServicePendienteResponse(b.getId(), b.getCodigo(), b.getEstado(), viajes,
							viajesPorService, desde);
				})
				.filter(s -> s.viajesDesdeUltimoService() >= viajesPorService)
				.toList();
	}

	private Usuario admin(Long adminId) {
		return usuarioRepository.findById(adminId)
				.orElseThrow(() -> new IllegalStateException("usuario autenticado no encontrado"));
	}
}
