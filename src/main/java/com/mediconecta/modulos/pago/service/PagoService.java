package com.mediconecta.modulos.pago.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.mediconecta.modulos.membresia.entity.EstadoSuscripcion;
import com.mediconecta.modulos.membresia.entity.Membresia;
import com.mediconecta.modulos.membresia.entity.SuscripcionUsuario;
import com.mediconecta.modulos.membresia.repository.SuscripcionUsuarioRepository;
import com.mediconecta.modulos.pago.dto.PagoResponse;
import com.mediconecta.modulos.pago.entity.ConceptoPago;
import com.mediconecta.modulos.pago.entity.EstadoPago;
import com.mediconecta.modulos.pago.entity.Pago;
import com.mediconecta.modulos.pago.repository.PagoRepository;
import com.mediconecta.modulos.strike.entity.Strike;
import com.mediconecta.modulos.strike.repository.StrikeRepository;
import com.mediconecta.modulos.usuario.entity.Rol;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.modulos.viaje.entity.Viaje;


@Service
public class PagoService {

	private final PagoRepository pagoRepository;
	private final StrikeRepository strikeRepository;
	private final SuscripcionUsuarioRepository suscripcionUsuarioRepository;

	public PagoService(PagoRepository pagoRepository, StrikeRepository strikeRepository,
			SuscripcionUsuarioRepository suscripcionUsuarioRepository) {
		this.pagoRepository = pagoRepository;
		this.strikeRepository = strikeRepository;
		this.suscripcionUsuarioRepository = suscripcionUsuarioRepository;
	}

	/** Punto unico de alta de pagos: lo usan viaje (tarifa/tiempo extra) y membresia (contratacion). */
	@Transactional
	public Pago crear(Usuario usuario, Viaje viaje, Membresia membresia, ConceptoPago concepto, BigDecimal monto) {
		Pago pago = new Pago(usuario, viaje, membresia, concepto, monto);
		return pagoRepository.save(pago);
	}

	@Transactional(readOnly = true)
	public List<PagoResponse> listarPropios(Long usuarioId) {
		return pagoRepository.findByUsuarioIdOrderByFechaCreacionDesc(usuarioId).stream()
				.map(PagoResponse::desde)
				.toList();
	}

	@Transactional(readOnly = true)
	public PagoResponse obtener(Usuario solicitante, Long id) {
		return PagoResponse.desde(buscarConPermiso(solicitante, id));
	}

	/** El pago de plan que el usuario tiene sin pagar, si hay. Puede haber uno solo (ver contratar). */
	@Transactional(readOnly = true)
	public Optional<Pago> buscarMembresiaPendiente(Long usuarioId) {
		return pagoRepository.findByUsuarioIdAndConceptoAndEstado(usuarioId, ConceptoPago.MEMBRESIA, EstadoPago.PENDIENTE)
				.stream()
				.findFirst();
	}

	/** Confirmacion manual: la del modo simulado (sin Mercado Pago) y la de soporte. */
	@Transactional
	public PagoResponse confirmar(Usuario solicitante, Long id, String referenciaPasarela) {
		return aplicarConfirmacion(buscarConPermiso(solicitante, id, true), referenciaPasarela);
	}

	/**
	 * Confirmacion que dispara la pasarela (webhook o retorno del checkout). No hay usuario
	 * que chequear: quien llama ya verifico contra la API de Mercado Pago que el pago esta
	 * aprobado y que es de este Pago.
	 */
	@Transactional
	public PagoResponse confirmarPorPasarela(Long id, String referenciaPasarela) {
		Pago pago = pagoRepository.findByIdParaActualizar(id)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "pago no encontrado"));
		return aplicarConfirmacion(pago, referenciaPasarela);
	}

	private PagoResponse aplicarConfirmacion(Pago pago, String referenciaPasarela) {
		if (pago.getEstado() == EstadoPago.RECHAZADO) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "el pago fue rechazado: no se puede confirmar");
		}
		// Si no, pagar un cobro anulado saldaria un strike que soporte ya dio de baja.
		if (pago.getEstado() == EstadoPago.ANULADO) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "el pago fue anulado por soporte: no hay nada que pagar");
		}
		// Un pago devuelto no vuelve a PAGADO: si el cliente quiere el plan, tiene que pagar de nuevo.
		if (pago.getEstado() == EstadoPago.REEMBOLSADO) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "el pago fue reembolsado: no se puede confirmar");
		}

		/*
		 * Si ya estaba pagado, se devuelve el estado actual sin volver a aplicar los
		 * efectos. Es lo que vuelve idempotente al endpoint: un webhook repetido de la
		 * pasarela no puede generar una segunda suscripcion ni saldar dos veces.
		 */
		if (!pago.confirmar(referenciaPasarela)) {
			return PagoResponse.desde(pago);
		}

		if (pago.getConcepto() == ConceptoPago.TIEMPO_EXTRA) {
			Strike strike = strikeRepository.findByPagoId(pago.getId())
					.orElseThrow(() -> new IllegalStateException("pago de tiempo extra sin strike asociado"));
			strike.saldar();
		} else if (pago.getConcepto() == ConceptoPago.MEMBRESIA) {
			// Pago de un plan: lo activa. La duracion depende del tipo (INDIVIDUAL=1 dia, SEMANAL=7, MENSUAL=30).
			Instant inicio = Instant.now();
			/*
			 * Si ya hay un plan vigente, el nuevo arranca cuando termina ese en vez de
			 * pisarse con el. contratar() ya no deja generar un segundo pago de plan, pero
			 * puede haber uno pendiente de antes, y si la plata ya se cobro no se tira:
			 * los dias pagados se respetan.
			 */
			Optional<SuscripcionUsuario> vigente = suscripcionUsuarioRepository
					.findByUsuarioIdAndEstadoAndFechaFinAfter(pago.getUsuario().getId(), EstadoSuscripcion.ACTIVA, inicio);
			if (vigente.isPresent()) {
				inicio = vigente.get().getFechaFin();
			}
			Instant fin = inicio.plus(pago.getMembresia().getTipo().duracionDias(), ChronoUnit.DAYS);
			SuscripcionUsuario nueva = suscripcionUsuarioRepository.save(
					new SuscripcionUsuario(pago.getUsuario(), pago.getMembresia(), inicio, fin));
			pago.asociarSuscripcion(nueva);
		}

		return PagoResponse.desde(pago);
	}

	/** Si el usuario no paga el tiempo extra, el strike sigue ACTIVO: no hay reintento automatico. */
	@Transactional
	public PagoResponse rechazar(Usuario solicitante, Long id) {
		Pago pago = buscarConPermiso(solicitante, id, true);
		if (!pago.rechazar() && pago.getEstado() == EstadoPago.PAGADO) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "el pago ya fue confirmado: no se puede rechazar");
		}
		return PagoResponse.desde(pago);
	}

	public Pago buscarConPermiso(Usuario solicitante, Long id) {
		return buscarConPermiso(solicitante, id, false);
	}

	/** bloquear: para lo que cambia el estado del pago (ver PagoRepository.findByIdParaActualizar). */
	private Pago buscarConPermiso(Usuario solicitante, Long id, boolean bloquear) {
		Pago pago = (bloquear ? pagoRepository.findByIdParaActualizar(id) : pagoRepository.findById(id))
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "pago no encontrado"));

		boolean esDueño = pago.getUsuario().getId().equals(solicitante.getId());
		if (!esDueño && !solicitante.getRol().incluye(Rol.ADMIN)) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "no podes operar sobre el pago de otro usuario");
		}
		return pago;
	}
}
