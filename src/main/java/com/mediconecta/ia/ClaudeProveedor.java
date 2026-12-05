package com.mediconecta.ia;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.models.beta.messages.BetaOutputConfig;
import com.anthropic.models.beta.messages.BetaStopReason;
import com.anthropic.models.beta.messages.MessageCreateParams;
import com.anthropic.models.beta.messages.StructuredMessage;


/** Claude, con el SDK oficial. La API key vive solo en el backend (variable ANTHROPIC_API_KEY). */
@Component
public class ClaudeProveedor implements ProveedorIA {

	private static final long MAX_TOKENS = 4_000;

	private final AnthropicClient cliente;
	private final String modelo;

	public ClaudeProveedor(@Value("${app.ia.api-key:}") String apiKey, @Value("${app.ia.modelo}") String modelo,
			@Value("${app.ia.url}") String url, @Value("${app.ia.timeout}") Duration timeout) {
		this.modelo = modelo;
		// Sin reintentos: el SDK reintenta los timeouts y la espera total se multiplicaria.
		this.cliente = apiKey.isBlank() ? null
				: AnthropicOkHttpClient.builder().apiKey(apiKey.trim()).baseUrl(url).timeout(timeout).maxRetries(0).build();
	}

	@Override
	public boolean habilitado() {
		return cliente != null;
	}

	@Override
	public <T> T completar(String instrucciones, String datos, Class<T> formato) {
		StructuredMessage<T> respuesta = cliente.beta().messages().create(MessageCreateParams.builder()
				.model(modelo)
				.maxTokens(MAX_TOKENS)
				.system(instrucciones)
				.addUserMessage(datos)
				// Si el modelo rechaza el pedido por sus filtros, Anthropic prueba con otro.
				.addBeta("server-side-fallback-2026-07-01")
				.fallbacksDefault()
				// Tarea corta: esfuerzo bajo para que responda rapido.
				.outputConfig(formato, BetaOutputConfig.Effort.LOW)
				.build());

		if (respuesta.stopReason().filter(BetaStopReason.REFUSAL::equals).isPresent()) {
			throw new IllegalStateException("el modelo no quiso responder");
		}
		return respuesta.content().stream()
				.flatMap(bloque -> bloque.text().stream())
				.findFirst()
				.orElseThrow(() -> new IllegalStateException("el modelo no devolvio texto"))
				.text();
	}
}
