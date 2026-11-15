package com.mediconecta.modulos.pago.controller;

import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.mediconecta.modulos.pago.dto.CheckoutResponse;
import com.mediconecta.modulos.pago.dto.PasarelaResponse;
import com.mediconecta.modulos.pago.dto.SincronizacionPagoResponse;
import com.mediconecta.modulos.pago.entity.ResultadoWebhook;
import com.mediconecta.modulos.pago.mercadopago.FirmaWebhookMercadoPago;
import com.mediconecta.modulos.pago.mercadopago.MercadoPagoService;
import com.mediconecta.modulos.pago.service.WebhookLogService;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;
import com.mediconecta.seguridad.UserPrincipal;


@RestController
@RequestMapping("/api/pagos")
public class MercadoPagoController {

	private static final Logger log = LoggerFactory.getLogger(MercadoPagoController.class);

	private final MercadoPagoService mercadoPagoService;
	private final FirmaWebhookMercadoPago firmaWebhook;
	private final UsuarioRepository usuarioRepository;
	private final WebhookLogService webhookLogService;

	public MercadoPagoController(MercadoPagoService mercadoPagoService, FirmaWebhookMercadoPago firmaWebhook,
			UsuarioRepository usuarioRepository, WebhookLogService webhookLogService) {
		this.mercadoPagoService = mercadoPagoService;
		this.firmaWebhook = firmaWebhook;
		this.usuarioRepository = usuarioRepository;
		this.webhookLogService = webhookLogService;
	}

	@GetMapping("/pasarela")
	public ResponseEntity<PasarelaResponse> pasarela() {
		return ResponseEntity.ok(new PasarelaResponse(mercadoPagoService.habilitado() ? "MERCADO_PAGO" : "SIMULADA"));
	}

	/** Crea el checkout de Mercado Pago y devuelve la URL a la que hay que mandar al usuario. */
	@PostMapping("/{id}/checkout")
	public ResponseEntity<CheckoutResponse> checkout(@AuthenticationPrincipal UserPrincipal principal,
			@PathVariable Long id, @RequestHeader(value = HttpHeaders.ORIGIN, required = false) String origen) {
		return ResponseEntity.ok(mercadoPagoService.iniciarCheckout(usuarioActual(principal), id, origen));
	}

	/** Al volver del checkout: consulta a MP como salio el pago y lo confirma si se aprobo. */
	@PostMapping("/{id}/sincronizar")
	public ResponseEntity<SincronizacionPagoResponse> sincronizar(@AuthenticationPrincipal UserPrincipal principal,
			@PathVariable Long id) {
		return ResponseEntity.ok(mercadoPagoService.sincronizar(usuarioActual(principal), id));
	}

	/**
	 * Webhook de Mercado Pago. Es publico (lo llama MP, sin JWT): la autenticidad la dan
	 * la firma x-signature y, sobre todo, que el pago se vuelve a pedir a la API de MP.
	 *
	 * Llega en dos formatos: el actual (?data.id=123&type=payment y JSON con data.id) y el
	 * IPN viejo (?id=123&topic=payment). Todo lo que no sea un pago se responde 200 y se
	 * ignora: si no, MP lo reintenta durante dias.
	 */
	@PostMapping("/webhook/mercadopago")
	public ResponseEntity<Void> webhook(@RequestParam Map<String, String> query,
			@RequestBody(required = false) Map<String, Object> cuerpo,
			@RequestHeader(value = "x-signature", required = false) String firma,
			@RequestHeader(value = "x-request-id", required = false) String requestId) {
		String tipo = primero(query.get("type"), valor(cuerpo, "type"), query.get("topic"));
		String dataIdQuery = query.get("data.id");
		String paymentId = primero(dataIdQuery, dataId(cuerpo), query.get("id"));

		// Todo lo que llega queda en la bitacora del panel, incluso lo que se ignora o falla.
		Long registro = webhookLogService.recibir(tipo, paymentId, requestId);

		if (!"payment".equals(tipo)) {
			webhookLogService.resolver(registro, ResultadoWebhook.IGNORADO, "No es una notificación de pago");
			return ResponseEntity.ok().build();
		}
		if (paymentId == null || paymentId.isBlank()) {
			webhookLogService.resolver(registro, ResultadoWebhook.IGNORADO, "No trae el id del pago");
			return ResponseEntity.ok().build();
		}

		if (!firmaWebhook.esValida(firma, requestId, dataIdQuery != null ? dataIdQuery : paymentId)) {
			log.warn("webhook de MP con firma invalida para el pago {}: se rechaza", paymentId);
			webhookLogService.resolver(registro, ResultadoWebhook.FIRMA_INVALIDA, "La firma x-signature no coincide");
			return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
		}

		// Si la API de MP falla, la excepcion sale como 500 y MP reintenta mas tarde.
		try {
			if (!mercadoPagoService.habilitado()) {
				webhookLogService.resolver(registro, ResultadoWebhook.IGNORADO, "Mercado Pago no está configurado en esta app");
				return ResponseEntity.ok().build();
			}
			mercadoPagoService.procesarNotificacion(paymentId);
			webhookLogService.resolver(registro, ResultadoWebhook.PROCESADO, "Consultado en Mercado Pago y aplicado");
		} catch (RuntimeException e) {
			webhookLogService.resolver(registro, ResultadoWebhook.ERROR, String.valueOf(e.getMessage()));
			throw e;
		}
		return ResponseEntity.ok().build();
	}

	private Usuario usuarioActual(UserPrincipal principal) {
		return usuarioRepository.findById(principal.getId())
				.orElseThrow(() -> new IllegalStateException("usuario autenticado no encontrado"));
	}

	private static String valor(Map<String, Object> cuerpo, String clave) {
		if (cuerpo == null || cuerpo.get(clave) == null) {
			return null;
		}
		return cuerpo.get(clave).toString();
	}

	private static String dataId(Map<String, Object> cuerpo) {
		if (cuerpo != null && cuerpo.get("data") instanceof Map<?, ?> data && data.get("id") != null) {
			return data.get("id").toString();
		}
		return null;
	}

	private static String primero(String... valores) {
		for (String v : valores) {
			if (v != null && !v.isBlank()) {
				return v;
			}
		}
		return null;
	}
}
