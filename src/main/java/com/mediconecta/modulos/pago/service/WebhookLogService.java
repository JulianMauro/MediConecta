package com.mediconecta.modulos.pago.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.mediconecta.modulos.auditoria.service.AuditoriaService;
import com.mediconecta.modulos.pago.dto.PagoAdminDto.WebhookResponse;
import com.mediconecta.modulos.pago.entity.ResultadoWebhook;
import com.mediconecta.modulos.pago.entity.WebhookMercadoPago;
import com.mediconecta.modulos.pago.mercadopago.MercadoPagoService;
import com.mediconecta.modulos.pago.repository.WebhookMercadoPagoRepository;

/**
 * Bitacora de webhooks. Escribe en transacciones propias (REQUIRES_NEW) a proposito: si el
 * procesamiento falla y se revierte, el registro de que la notificacion llego tiene que quedar.
 */
@Service
public class WebhookLogService {

	private final WebhookMercadoPagoRepository repository;
	private final MercadoPagoService mercadoPagoService;
	private final AuditoriaService auditoriaService;

	public WebhookLogService(WebhookMercadoPagoRepository repository, MercadoPagoService mercadoPagoService,
			AuditoriaService auditoriaService) {
		this.repository = repository;
		this.mercadoPagoService = mercadoPagoService;
		this.auditoriaService = auditoriaService;
	}

	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public Long recibir(String tipo, String paymentId, String requestId) {
		return repository.save(new WebhookMercadoPago(tipo, paymentId, requestId)).getId();
	}

	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public void resolver(Long id, ResultadoWebhook resultado, String detalle) {
		repository.findById(id).ifPresent(w -> w.resolver(resultado, detalle));
	}

	@Transactional(readOnly = true)
	public Page<WebhookResponse> listar(ResultadoWebhook resultado, int pagina, int tamano) {
		Specification<WebhookMercadoPago> spec = (raiz, q, cb) -> resultado == null ? cb.conjunction()
				: cb.equal(raiz.get("resultado"), resultado);
		return repository.findAll(spec, PageRequest.of(Math.max(pagina, 0), Math.min(Math.max(tamano, 1), 200),
				Sort.by(Sort.Direction.DESC, "fechaRecepcion"))).map(WebhookResponse::desde);
	}

	/** Vuelve a correr el procesamiento de una notificacion que fallo, consultando de nuevo a MP. */
	public WebhookResponse reprocesar(Long adminId, Long id) {
		WebhookMercadoPago webhook = repository.findById(id)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "webhook no encontrado"));
		if (webhook.getResultado() == ResultadoWebhook.FIRMA_INVALIDA) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"la firma de este webhook no era válida: no se reprocesa");
		}
		if (webhook.getPaymentId() == null || webhook.getPaymentId().isBlank()) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "este webhook no trae un id de pago");
		}
		if (!mercadoPagoService.habilitado()) {
			throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
					"Mercado Pago no está configurado: no hay con quién confirmar");
		}
		try {
			mercadoPagoService.procesarNotificacion(webhook.getPaymentId());
			marcarReproceso(id, ResultadoWebhook.PROCESADO, "Reprocesado a mano desde el panel");
		} catch (RuntimeException e) {
			marcarReproceso(id, ResultadoWebhook.ERROR, "Falló el reproceso: " + e.getMessage());
			throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "No se pudo reprocesar: " + e.getMessage());
		}
		auditoriaService.registrar(adminId, "REPROCESAR_WEBHOOK", "WEBHOOK", id,
				"Webhook del pago de MP " + webhook.getPaymentId() + " reprocesado");
		return WebhookResponse.desde(repository.findById(id).orElseThrow());
	}

	/** Sin @Transactional a proposito: es una llamada interna (no pasa por el proxy) y cada save del repositorio ya es su propia transaccion. */
	private void marcarReproceso(Long id, ResultadoWebhook resultado, String detalle) {
		repository.findById(id).ifPresent(w -> {
			w.contarReintento();
			w.resolver(resultado, detalle);
			repository.save(w);
		});
	}
}
