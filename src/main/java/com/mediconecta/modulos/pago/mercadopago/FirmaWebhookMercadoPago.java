package com.mediconecta.modulos.pago.mercadopago;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;


/**
 * Valida el header x-signature de los webhooks de Mercado Pago.
 *
 * MP firma cada notificacion con HMAC-SHA256 usando la "clave secreta" que muestra el
 * panel de Webhooks de la aplicacion. El header viene asi:
 *
 *   x-signature: ts=1704908010,v1=618c85345248dd820d5fd456117c2ab2ef8eda45a0282ff693eac24131a5e839
 *
 * y lo firmado es el "manifest": id:{data.id};request-id:{x-request-id};ts:{ts};
 *
 * Es una segunda capa, no la unica: aunque alguien falsifique un webhook, el backend
 * nunca le cree al cuerpo, va a buscar el pago a la API de MP con su propio token. La
 * firma evita que cualquiera nos haga consultar la API (y gastar su limite) a voluntad.
 */
@Component
public class FirmaWebhookMercadoPago {

	private static final Logger log = LoggerFactory.getLogger(FirmaWebhookMercadoPago.class);

	private final String secreto;

	public FirmaWebhookMercadoPago(@Value("${app.mercadopago.webhook-secret:}") String secreto) {
		this.secreto = secreto == null ? "" : secreto.trim();
		if (this.secreto.isEmpty()) {
			log.warn("MP_WEBHOOK_SECRET vacio: los webhooks de Mercado Pago se aceptan sin validar la firma");
		}
	}

	public boolean esValida(String headerFirma, String requestId, String dataId) {
		if (secreto.isEmpty()) {
			return true;
		}
		if (headerFirma == null || headerFirma.isBlank()) {
			return false;
		}

		String ts = null;
		String v1 = null;
		for (String parte : headerFirma.split(",")) {
			String[] claveValor = parte.trim().split("=", 2);
			if (claveValor.length != 2) {
				continue;
			}
			switch (claveValor[0].trim()) {
				case "ts" -> ts = claveValor[1].trim();
				case "v1" -> v1 = claveValor[1].trim();
				default -> {
				}
			}
		}
		if (ts == null || v1 == null) {
			return false;
		}

		// Segun la doc de MP, cada parte va solo si el valor vino en la notificacion,
		// y el id alfanumerico se firma en minuscula.
		StringBuilder manifest = new StringBuilder();
		if (dataId != null && !dataId.isBlank()) {
			manifest.append("id:").append(dataId.toLowerCase(Locale.ROOT)).append(';');
		}
		if (requestId != null && !requestId.isBlank()) {
			manifest.append("request-id:").append(requestId).append(';');
		}
		manifest.append("ts:").append(ts).append(';');

		String esperado = hmacSha256Hex(manifest.toString());
		// Comparacion en tiempo constante: no filtra por timing cuantos caracteres acerto.
		return MessageDigest.isEqual(esperado.getBytes(StandardCharsets.UTF_8),
				v1.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8));
	}

	String hmacSha256Hex(String mensaje) {
		try {
			Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(new SecretKeySpec(secreto.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
			return HexFormat.of().formatHex(mac.doFinal(mensaje.getBytes(StandardCharsets.UTF_8)));
		} catch (Exception e) {
			throw new IllegalStateException("no se pudo calcular la firma HMAC", e);
		}
	}
}
