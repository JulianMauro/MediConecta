package com.mediconecta.modulos.pago.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import com.mediconecta.modulos.auditoria.service.AuditoriaService;
import com.mediconecta.modulos.membresia.entity.EstadoSuscripcion;
import com.mediconecta.modulos.membresia.entity.SuscripcionUsuario;
import com.mediconecta.modulos.pago.dto.PagoAdminDto.PagoAdminResponse;
import com.mediconecta.modulos.pago.dto.PagoAdminDto.ReintentoMasivoResponse;
import com.mediconecta.modulos.pago.dto.PagoAdminDto.ReintentoResponse;
import com.mediconecta.modulos.pago.dto.SincronizacionPagoResponse;
import com.mediconecta.modulos.pago.entity.ConceptoPago;
import com.mediconecta.modulos.pago.entity.EstadoPago;
import com.mediconecta.modulos.pago.entity.Pago;
import com.mediconecta.modulos.pago.mercadopago.MercadoPagoCliente;
import com.mediconecta.modulos.pago.mercadopago.MercadoPagoService;
import com.mediconecta.modulos.pago.repository.PagoRepository;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;

import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;

/** Lo que un admin hace con los pagos desde el panel: mirarlos todos, devolver plata y reintentar los pendientes. */
@Service
public class PagoAdminService {

	private final PagoRepository pagoRepository;
	private final UsuarioRepository usuarioRepository;
	private final MercadoPagoCliente mercadoPagoCliente;
	private final MercadoPagoService mercadoPagoService;
	private final AuditoriaService auditoriaService;

	public PagoAdminService(PagoRepository pagoRepository, UsuarioRepository usuarioRepository,
			MercadoPagoCliente mercadoPagoCliente, MercadoPagoService mercadoPagoService,
			AuditoriaService auditoriaService) {
		this.pagoRepository = pagoRepository;
		this.usuarioRepository = usuarioRepository;
		this.mercadoPagoCliente = mercadoPagoCliente;
		this.mercadoPagoService = mercadoPagoService;
		this.auditoriaService = auditoriaService;
	}

	@Transactional(readOnly = true)
	public Page<PagoAdminResponse> listar(EstadoPago estado, ConceptoPago concepto, String q, Instant desde,
			Instant hasta, int pagina, int tamano) {
		Specification<Pago> spec = (raiz, query, cb) -> {
			if (query.getResultType() != Long.class && query.getResultType() != long.class) {
				raiz.fetch("usuario", JoinType.INNER);
				raiz.fetch("membresia", JoinType.LEFT);
				raiz.fetch("viaje", JoinType.LEFT);
			}
			List<Predicate> filtros = new ArrayList<>();
			if (estado != null) {
				filtros.add(cb.equal(raiz.get("estado"), estado));
			}
			if (concepto != null) {
				filtros.add(cb.equal(raiz.get("concepto"), concepto));
			}
			if (desde != null) {
				filtros.add(cb.greaterThanOrEqualTo(raiz.get("fechaCreacion"), desde));
			}
			if (hasta != null) {
				filtros.add(cb.lessThan(raiz.get("fechaCreacion"), hasta));
			}
			if (q != null && !q.isBlank()) {
				String patron = "%" + q.trim().toLowerCase() + "%";
				List<Predicate> alguno = new ArrayList<>();
				alguno.add(cb.like(cb.lower(raiz.join("usuario").get("email")), patron));
				alguno.add(cb.like(cb.lower(cb.coalesce(raiz.<String>get("referenciaPasarela"), "")), patron));
				alguno.add(cb.like(cb.lower(cb.coalesce(raiz.<String>get("referenciaExterna"), "")), patron));
				try {
					alguno.add(cb.equal(raiz.get("id"), Long.parseLong(q.trim())));
				} catch (NumberFormatException ignorado) {
					// no es un numero: se busca solo por texto
				}
				filtros.add(cb.or(alguno.toArray(new Predicate[0])));
			}
			return cb.and(filtros.toArray(new Predicate[0]));
		};
		return pagoRepository.findAll(spec, PageRequest.of(Math.max(pagina, 0), Math.min(Math.max(tamano, 1), 200),
				Sort.by(Sort.Direction.DESC, "fechaCreacion", "id"))).map(PagoAdminResponse::desde);
	}

	/**
	 * Devuelve la plata de un pago cobrado. Con Mercado Pago y un cobro de MP, el reembolso se
	 * hace primero alla: si MP lo rechaza no se toca nada aca. Si el pago se confirmo a mano (modo
	 * simulado, o por soporte) no hay nada que devolver en una pasarela: queda registrado y la
	 * devolucion de la plata es por fuera.
	 *
	 * Un pago de plan cancela la suscripcion que activo. Un pago de tiempo extra NO toca el strike:
	 * si el cobro estaba mal, anular el strike es otra decision (y otra accion).
	 */
	@Transactional
	public PagoAdminResponse reembolsar(Long adminId, Long pagoId, String motivo) {
		Pago pago = pagoRepository.findByIdParaActualizar(pagoId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "pago no encontrado"));
		if (pago.getEstado() != EstadoPago.PAGADO) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"solo se reembolsa un pago PAGADO: este está " + pago.getEstado());
		}

		String referenciaReembolso = null;
		boolean enPasarela = mercadoPagoCliente.habilitado() && esIdDeMercadoPago(pago.getReferenciaPasarela());
		if (enPasarela) {
			try {
				referenciaReembolso = mercadoPagoCliente.reembolsar(pago.getReferenciaPasarela());
			} catch (RestClientException e) {
				throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
						"Mercado Pago no aceptó el reembolso: " + e.getMessage());
			}
		}

		pago.reembolsar(motivo.trim(), referenciaReembolso);

		String efecto = "";
		SuscripcionUsuario suscripcion = pago.getSuscripcion();
		if (pago.getConcepto() == ConceptoPago.MEMBRESIA && suscripcion != null
				&& suscripcion.getEstado() == EstadoSuscripcion.ACTIVA) {
			suscripcion.cancelar();
			efecto = "; se canceló la suscripción #" + suscripcion.getId();
		}
		auditoriaService.registrar(adminId, "REEMBOLSAR_PAGO", "PAGO", pagoId,
				"Pago #" + pagoId + " de $" + pago.getMonto() + " reembolsado"
						+ (enPasarela ? " en Mercado Pago (reembolso " + referenciaReembolso + ")" : " (sin pasarela: la devolución es manual)")
						+ efecto,
				motivo);
		return PagoAdminResponse.desde(pago);
	}

	/** Le pregunta a Mercado Pago como quedo este pago pendiente, y lo confirma si MP lo cobro. */
	public ReintentoResponse reintentar(Long adminId, Long pagoId) {
		if (!mercadoPagoService.habilitado()) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"la app está en modo simulado: no hay pasarela que consultar. Confirmá el pago a mano.");
		}
		Usuario admin = usuarioRepository.findById(adminId)
				.orElseThrow(() -> new IllegalStateException("usuario autenticado no encontrado"));
		Pago antes = pagoRepository.findById(pagoId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "pago no encontrado"));
		if (antes.getEstado() != EstadoPago.PENDIENTE) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "solo se reintenta un pago PENDIENTE: este está " + antes.getEstado());
		}
		if (antes.getReferenciaExterna() == null) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"el cliente nunca llegó al checkout de Mercado Pago: no hay nada que consultar");
		}

		SincronizacionPagoResponse resultado = mercadoPagoService.sincronizar(admin, pagoId);
		auditoriaService.registrar(adminId, "REINTENTAR_PAGO", "PAGO", pagoId,
				"Se consultó a Mercado Pago por el pago #" + pagoId + ": " + resultado.pago().estado()
						+ (resultado.estadoMercadoPago() != null ? " (MP: " + resultado.estadoMercadoPago() + ")" : ""));
		return new ReintentoResponse(pagoId, resultado.pago().estado(), resultado.estadoMercadoPago(),
				resultado.detalleMercadoPago());
	}

	/** Reintenta de una todos los pendientes que ya pasaron por el checkout. */
	public ReintentoMasivoResponse reintentarPendientes(Long adminId) {
		if (!mercadoPagoService.habilitado()) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"la app está en modo simulado: no hay pasarela que consultar");
		}
		Usuario admin = usuarioRepository.findById(adminId)
				.orElseThrow(() -> new IllegalStateException("usuario autenticado no encontrado"));
		List<Pago> pendientes = pagoRepository.findAll().stream()
				.filter(p -> p.getEstado() == EstadoPago.PENDIENTE && p.getReferenciaExterna() != null)
				.toList();
		int confirmados = 0;
		int fallidos = 0;
		for (Pago p : pendientes) {
			try {
				if (mercadoPagoService.sincronizar(admin, p.getId()).pago().estado() == EstadoPago.PAGADO) {
					confirmados++;
				}
			} catch (RuntimeException e) {
				fallidos++;
			}
		}
		auditoriaService.registrar(adminId, "REINTENTAR_PENDIENTES", "PAGO", null,
				pendientes.size() + " pagos pendientes revisados contra Mercado Pago: " + confirmados + " confirmados, "
						+ fallidos + " con error");
		return new ReintentoMasivoResponse(pendientes.size(), confirmados, fallidos);
	}

	/** Los ids de pago de MP son numericos; las referencias manuales ("CUPON-X", texto libre) no. */
	static boolean esIdDeMercadoPago(String referencia) {
		return referencia != null && referencia.matches("\\d{4,}");
	}
}
