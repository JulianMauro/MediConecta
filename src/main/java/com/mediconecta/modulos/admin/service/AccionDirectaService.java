package com.mediconecta.modulos.admin.service;

import java.math.BigDecimal;
import java.time.Instant;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.mediconecta.modulos.almacen.entity.Almacen;
import com.mediconecta.modulos.almacen.repository.AlmacenRepository;
import com.mediconecta.modulos.auditoria.service.AuditoriaService;
import com.mediconecta.modulos.estacion.entity.Anclaje;
import com.mediconecta.modulos.estacion.repository.AnclajeRepository;
import com.mediconecta.modulos.estacion.service.AnclajeService;
import com.mediconecta.modulos.membresia.entity.EstadoSuscripcion;
import com.mediconecta.modulos.membresia.repository.SuscripcionUsuarioRepository;
import com.mediconecta.modulos.notificacion.entity.TipoNotificacion;
import com.mediconecta.modulos.notificacion.service.NotificacionService;
import com.mediconecta.modulos.pago.entity.ConceptoPago;
import com.mediconecta.modulos.pago.entity.EstadoPago;
import com.mediconecta.modulos.pago.entity.Pago;
import com.mediconecta.modulos.pago.repository.PagoRepository;
import com.mediconecta.modulos.pago.service.PagoService;
import com.mediconecta.modulos.soporte.dto.CerrarViajeRequest;
import com.mediconecta.modulos.strike.entity.EstadoStrike;
import com.mediconecta.modulos.strike.entity.Strike;
import com.mediconecta.modulos.strike.repository.StrikeRepository;
import com.mediconecta.modulos.strike.service.StrikeService;
import com.mediconecta.modulos.usuario.entity.BloqueoCuenta;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.modulos.usuario.repository.BloqueoCuentaRepository;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;
import com.mediconecta.modulos.viaje.entity.Viaje;
import com.mediconecta.modulos.viaje.repository.ViajeRepository;
import com.mediconecta.modulos.viaje.service.ViajeService;

/**
 * Acciones que un admin hace directo desde el panel, sin esperar un ticket. Son las mismas
 * que SoporteService ofrece dentro de un ticket (cerrar un viaje, anular un strike, confirmar un
 * pago, desbloquear, bajar un anclaje) con las mismas reglas, pero sin ticket ni chat: el
 * rastro es el registro de auditoria (con el motivo obligatorio) y un aviso al usuario.
 */
@Service
public class AccionDirectaService {

	private final ViajeRepository viajeRepository;
	private final ViajeService viajeService;
	private final AlmacenRepository almacenRepository;
	private final StrikeRepository strikeRepository;
	private final BloqueoCuentaRepository bloqueoCuentaRepository;
	private final PagoRepository pagoRepository;
	private final PagoService pagoService;
	private final SuscripcionUsuarioRepository suscripcionUsuarioRepository;
	private final UsuarioRepository usuarioRepository;
	private final AnclajeService anclajeService;
	private final AnclajeRepository anclajeRepository;
	private final NotificacionService notificacionService;
	private final AuditoriaService auditoriaService;

	public AccionDirectaService(ViajeRepository viajeRepository, ViajeService viajeService,
			AlmacenRepository almacenRepository, StrikeRepository strikeRepository,
			BloqueoCuentaRepository bloqueoCuentaRepository, PagoRepository pagoRepository, PagoService pagoService,
			SuscripcionUsuarioRepository suscripcionUsuarioRepository, UsuarioRepository usuarioRepository,
			AnclajeService anclajeService, AnclajeRepository anclajeRepository,
			NotificacionService notificacionService, AuditoriaService auditoriaService) {
		this.viajeRepository = viajeRepository;
		this.viajeService = viajeService;
		this.almacenRepository = almacenRepository;
		this.strikeRepository = strikeRepository;
		this.bloqueoCuentaRepository = bloqueoCuentaRepository;
		this.pagoRepository = pagoRepository;
		this.pagoService = pagoService;
		this.suscripcionUsuarioRepository = suscripcionUsuarioRepository;
		this.usuarioRepository = usuarioRepository;
		this.anclajeService = anclajeService;
		this.anclajeRepository = anclajeRepository;
		this.notificacionService = notificacionService;
		this.auditoriaService = auditoriaService;
	}

	@Transactional
	public String cerrarViaje(Long adminId, Long viajeId, CerrarViajeRequest request) {
		boolean enAnclaje = request.anclajeDestinoId() != null;
		if (enAnclaje == (request.almacenId() != null)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
					"elegi donde queda la bici: un anclaje o un almacen, no ambos ni ninguno");
		}
		if (!enAnclaje && request.estadoBicicleta() == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
					"si la bici va a un almacen, indica si queda EN_REPARACION o DESACTIVADA");
		}
		Viaje viaje = viajeRepository.findParaModificar(viajeId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "viaje no encontrado"));
		if (viaje.getFechaFin() != null) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "el viaje ya estaba cerrado");
		}
		Instant fin = request.fechaFin() != null ? request.fechaFin() : Instant.now();

		String dondeQuedo;
		if (enAnclaje) {
			viajeService.cerrarEnAnclaje(viaje, request.anclajeDestinoId(), fin, request.condonarExceso());
			dondeQuedo = "la bici " + viaje.getBicicleta().getCodigo() + " quedó anclada";
		} else {
			Almacen almacen = almacenRepository.findById(request.almacenId())
					.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "almacen no encontrado"));
			viajeService.cerrarEnAlmacen(viaje, almacen, request.estadoBicicleta(), fin, request.condonarExceso());
			dondeQuedo = "la bici " + viaje.getBicicleta().getCodigo() + " fue al almacén " + almacen.getNombre();
		}

		String detalle = "Viaje #" + viajeId + " de " + viaje.getUsuario().getEmail() + " cerrado a mano: " + dondeQuedo
				+ " (" + viaje.duracionMinutos() + " min)";
		auditoriaService.registrar(adminId, "CERRAR_VIAJE", "VIAJE", viajeId, detalle, request.motivo());
		notificacionService.crear(viaje.getUsuario(), viaje, TipoNotificacion.SOPORTE,
				"Cerramos tu viaje #" + viajeId + ": " + dondeQuedo + ". Motivo: " + request.motivo());
		return detalle;
	}

	@Transactional
	public String anularStrike(Long adminId, Long strikeId, String motivo) {
		Strike strike = strikeRepository.findParaModificar(strikeId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "strike no encontrado"));
		if (strike.getEstado() == EstadoStrike.SALDADO) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"el strike ya esta saldado: el usuario lo pago y no hay reintegros (reembolsá el pago si corresponde)");
		}
		if (strike.getEstado() == EstadoStrike.ANULADO) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "el strike ya estaba anulado");
		}

		StringBuilder detalle = new StringBuilder("Strike del viaje #" + strike.getViaje().getId() + " de "
				+ strike.getUsuario().getEmail() + " anulado");
		strike.anular();
		if (strike.getPago() != null && strike.getPago().getEstado() != EstadoPago.PAGADO) {
			BigDecimal monto = strike.getPago().getMonto();
			strike.getPago().anular();
			detalle.append(" junto con su cobro de $").append(monto);
		}
		Long usuarioId = strike.getUsuario().getId();
		long activos = strikeRepository.findByUsuarioIdAndEstado(usuarioId, EstadoStrike.ACTIVO).size();
		if (activos < StrikeService.STRIKES_PARA_BLOQUEAR) {
			Usuario admin = admin(adminId);
			if (bloqueoCuentaRepository.findByUsuarioIdAndActivoTrue(usuarioId).map(b -> {
				b.desbloquear(admin);
				return true;
			}).orElse(false)) {
				detalle.append("; la cuenta quedó desbloqueada");
			}
		}
		auditoriaService.registrar(adminId, "ANULAR_STRIKE", "STRIKE", strikeId, detalle.toString(), motivo);
		notificacionService.crear(strike.getUsuario(), strike.getViaje(), TipoNotificacion.SOPORTE,
				"Anulamos tu strike del viaje #" + strike.getViaje().getId() + ". Motivo: " + motivo);
		return detalle.toString();
	}

	/** Confirma a mano un pago pendiente (cobro en mano, comprobante, falla de la pasarela...). */
	@Transactional
	public String confirmarPago(Long adminId, Long pagoId, String referencia, String motivo) {
		Pago pago = pagoRepository.findById(pagoId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "pago no encontrado"));
		if (pago.getEstado() != EstadoPago.PENDIENTE) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"solo se confirma un pago PENDIENTE, este esta " + pago.getEstado());
		}
		if (pago.getConcepto() == ConceptoPago.MEMBRESIA && suscripcionUsuarioRepository
				.findByUsuarioIdAndEstadoAndFechaFinAfter(pago.getUsuario().getId(), EstadoSuscripcion.ACTIVA, Instant.now())
				.isPresent()) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"el usuario ya tiene un plan vigente: confirmar este pago le dejaria dos planes activos");
		}
		String ref = referencia == null || referencia.isBlank() ? "MANUAL-ADMIN-" + adminId : referencia.trim();
		pagoService.confirmar(admin(adminId), pagoId, ref);

		String detalle = "Pago #" + pagoId + " de $" + pago.getMonto() + " de " + pago.getUsuario().getEmail()
				+ " confirmado a mano (ref. " + ref + ")";
		auditoriaService.registrar(adminId, "CONFIRMAR_PAGO", "PAGO", pagoId, detalle, motivo);
		notificacionService.crear(pago.getUsuario(), pago.getViaje(), TipoNotificacion.SOPORTE,
				"Confirmamos tu pago de $" + pago.getMonto() + ". Motivo: " + motivo);
		return detalle;
	}

	@Transactional
	public String desbloquear(Long adminId, Long usuarioId, String motivo) {
		Usuario usuario = usuarioRepository.findById(usuarioId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "usuario no encontrado"));
		BloqueoCuenta bloqueo = bloqueoCuentaRepository.findByUsuarioIdAndActivoTrue(usuarioId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "la cuenta no esta bloqueada"));
		bloqueo.desbloquear(admin(adminId));

		String detalle = "Cuenta de " + usuario.getEmail() + " desbloqueada";
		auditoriaService.registrar(adminId, "DESBLOQUEAR_CUENTA", "USUARIO", usuarioId, detalle, motivo);
		notificacionService.crear(usuario, null, TipoNotificacion.SOPORTE,
				"Desbloqueamos tu cuenta: ya podés volver a sacar bicis. Motivo: " + motivo);
		return detalle;
	}

	@Transactional
	public String anclajeFueraDeServicio(Long adminId, Long anclajeId, String motivo) {
		anclajeService.marcarFueraServicio(anclajeId);
		Anclaje anclaje = anclajeRepository.findById(anclajeId).orElseThrow();
		String detalle = "Dock " + anclaje.getNumero() + " de la estación " + anclaje.getEstacion().getId() + " fuera de servicio";
		auditoriaService.registrar(adminId, "ANCLAJE_FUERA_SERVICIO", "ANCLAJE", anclajeId, detalle, motivo);
		return detalle;
	}

	@Transactional
	public String habilitarAnclaje(Long adminId, Long anclajeId, String motivo) {
		anclajeService.habilitar(anclajeId);
		Anclaje anclaje = anclajeRepository.findById(anclajeId).orElseThrow();
		String detalle = "Dock " + anclaje.getNumero() + " de la estación " + anclaje.getEstacion().getId() + " habilitado";
		auditoriaService.registrar(adminId, "HABILITAR_ANCLAJE", "ANCLAJE", anclajeId, detalle, motivo);
		return detalle;
	}

	private Usuario admin(Long adminId) {
		return usuarioRepository.findById(adminId)
				.orElseThrow(() -> new IllegalStateException("usuario autenticado no encontrado"));
	}
}
