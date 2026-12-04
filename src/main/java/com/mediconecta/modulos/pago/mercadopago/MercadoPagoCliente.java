package com.mediconecta.modulos.pago.mercadopago;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;


/**
 * Cliente HTTP de la API de Mercado Pago. Solo traduce: no decide nada de negocio.
 *
 * Va contra la API REST directo y no con el SDK oficial (com.mercadopago:sdk-java):
 * son tres llamadas, y el SDK trae su propio cliente HTTP y su propio Gson, que no
 * suman nada y son una dependencia mas para mantener alineada con Spring Boot.
 *
 * El Access Token es el secreto de la cuenta vendedora: vive solo en el backend
 * (variable MP_ACCESS_TOKEN) y nunca viaja al front.
 */
@Component
public class MercadoPagoCliente {

	private static final ParameterizedTypeReference<Map<String, Object>> JSON = new ParameterizedTypeReference<>() {
	};

	/** Conexion y lectura: pasado este tiempo la llamada se corta, sin hilos colgados. */
	static final Duration TIMEOUT = Duration.ofSeconds(5);

	private final boolean habilitado;
	private final RestClient restClient;

	public MercadoPagoCliente(@Value("${app.mercadopago.access-token:}") String accessToken,
			@Value("${app.mercadopago.api-url:https://api.mercadopago.com}") String apiUrl) {
		this.habilitado = accessToken != null && !accessToken.isBlank();

		// Tope de 5 s por llamada (criterio de la catedra para externos que no responden).
		// Si MP no contesta a tiempo, RestClient tira ResourceAccessException y
		// MercadoPagoService lo traduce en un 503 con el pago intacto (sigue PENDIENTE).
		SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
		requestFactory.setConnectTimeout(TIMEOUT);
		requestFactory.setReadTimeout(TIMEOUT);

		this.restClient = RestClient.builder()
				.baseUrl(apiUrl)
				.requestFactory(requestFactory)
				.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + (habilitado ? accessToken.trim() : ""))
				.build();
	}

	/** Sin Access Token la app corre en modo simulado (el boton "Pagar" confirma directo). */
	public boolean habilitado() {
		return habilitado;
	}

	/** POST /checkout/preferences: crea el checkout al que se redirige al usuario. */
	public Preferencia crearPreferencia(Map<String, Object> preferencia) {
		Map<String, Object> respuesta = restClient.post()
				.uri("/checkout/preferences")
				.contentType(MediaType.APPLICATION_JSON)
				.body(preferencia)
				.retrieve()
				.body(JSON);
		if (respuesta == null) {
			throw new IllegalStateException("Mercado Pago no devolvio la preferencia");
		}
		String initPoint = texto(respuesta.get("init_point"));
		return new Preferencia(texto(respuesta.get("id")),
				initPoint != null ? initPoint : texto(respuesta.get("sandbox_init_point")));
	}

	/** GET /v1/payments/{id}. Vacio si MP no lo conoce (id inventado, o de otra cuenta). */
	public Optional<PagoMercadoPago> obtenerPago(String paymentId) {
		try {
			Map<String, Object> respuesta = restClient.get()
					.uri("/v1/payments/{id}", paymentId)
					.retrieve()
					.body(JSON);
			return Optional.ofNullable(respuesta).map(MercadoPagoCliente::aPago);
		} catch (HttpClientErrorException e) {
			if (e.getStatusCode() == HttpStatus.NOT_FOUND || e.getStatusCode() == HttpStatus.BAD_REQUEST) {
				return Optional.empty();
			}
			throw e;
		}
	}

	/**
	 * POST /v1/payments/{id}/refunds sin monto = reembolso total. Devuelve el id del reembolso.
	 * La clave de idempotencia evita devolver dos veces si el request se repite.
	 */
	public String reembolsar(String paymentId) {
		Map<String, Object> respuesta = restClient.post()
				.uri("/v1/payments/{id}/refunds", paymentId)
				.header("X-Idempotency-Key", "peoplebikes-refund-" + paymentId)
				.contentType(MediaType.APPLICATION_JSON)
				.body(Map.of())
				.retrieve()
				.body(JSON);
		return respuesta != null ? texto(respuesta.get("id")) : null;
	}

	/** GET /v1/payments/search: los intentos de pago de una external_reference, el mas nuevo primero. */
	public List<PagoMercadoPago> buscarPagos(String referenciaExterna) {
		Map<String, Object> respuesta = restClient.get()
				.uri(uri -> uri.path("/v1/payments/search")
						.queryParam("external_reference", referenciaExterna)
						.queryParam("sort", "date_created")
						.queryParam("criteria", "desc")
						.build())
				.retrieve()
				.body(JSON);
		if (respuesta == null || !(respuesta.get("results") instanceof List<?> resultados)) {
			return List.of();
		}
		return resultados.stream()
				.filter(Map.class::isInstance)
				.map(r -> aPago(castear(r)))
				.toList();
	}

	private static PagoMercadoPago aPago(Map<String, Object> json) {
		Object monto = json.get("transaction_amount");
		return new PagoMercadoPago(
				texto(json.get("id")),
				texto(json.get("status")),
				texto(json.get("status_detail")),
				texto(json.get("external_reference")),
				monto != null ? new BigDecimal(monto.toString()) : null,
				texto(json.get("currency_id")));
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> castear(Object mapa) {
		return (Map<String, Object>) mapa;
	}

	private static String texto(Object valor) {
		return valor != null ? valor.toString() : null;
	}

	public record Preferencia(String id, String urlCheckout) {
	}

	/** Lo que importa de un pago de MP. status: approved, pending, in_process, rejected, cancelled, refunded... */
	public record PagoMercadoPago(String id, String estado, String detalleEstado, String referenciaExterna,
			BigDecimal monto, String moneda) {

		public boolean aprobado() {
			return "approved".equals(estado);
		}
	}
}
