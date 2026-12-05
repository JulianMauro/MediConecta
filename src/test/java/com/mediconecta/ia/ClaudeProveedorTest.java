package com.mediconecta.ia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.mediconecta.modulos.tickets.ia.RespuestaSugerida;
import com.sun.net.httpserver.HttpServer;

/** El SDK real contra un servidor que contesta como la API de Claude: sin red ni costo. */
class ClaudeProveedorTest {

	private HttpServer servidor;
	private volatile String recibido;
	private volatile Instant llegada;
	private volatile String fin = "end_turn";
	private volatile Duration demora = Duration.ZERO;

	@BeforeEach
	void levantar() throws IOException {
		servidor = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
		servidor.setExecutor(Executors.newCachedThreadPool());
		servidor.createContext("/", pedido -> {
			llegada = Instant.now();
			recibido = new String(pedido.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
			try {
				Thread.sleep(demora.toMillis());
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			byte[] cuerpo = ("{\"id\":\"msg_1\",\"type\":\"message\",\"role\":\"assistant\",\"model\":\"claude-opus-5-5\","
					+ "\"content\":[{\"type\":\"text\",\"text\":\"{\\\"esSobreElServicio\\\":true,\\\"respuesta\\\":\\\"Hola\\\"}\"}],"
					+ "\"stop_reason\":\"" + fin + "\",\"stop_sequence\":null,"
					+ "\"usage\":{\"input_tokens\":1,\"output_tokens\":1}}").getBytes(StandardCharsets.UTF_8);
			pedido.getResponseHeaders().add("Content-Type", "application/json");
			pedido.sendResponseHeaders(200, cuerpo.length);
			pedido.getResponseBody().write(cuerpo);
			pedido.close();
		});
		servidor.start();
	}

	@AfterEach
	void bajar() {
		servidor.stop(0);
	}

	@Test
	void mandaInstruccionesYDatosPorSeparadoYTraduceLaRespuesta() {
		RespuestaSugerida respuesta = proveedor("clave").completar("las instrucciones", "los datos", RespuestaSugerida.class);

		assertThat(respuesta).isEqualTo(new RespuestaSugerida(true, "Hola"));
		assertThat(recibido).contains("\"model\":\"claude-opus-5-5\"", "\"system\":\"las instrucciones\"", "los datos");
	}

	@Test
	void siElModeloRechazaElPedidoEsUnError() {
		fin = "refusal";

		assertThatThrownBy(() -> proveedor("clave").completar("", "x", RespuestaSugerida.class))
				.isInstanceOf(IllegalStateException.class);
	}

	@Test
	void siTardaDeMasSeCorta() {
		demora = Duration.ofSeconds(6);

		assertThatThrownBy(() -> proveedor("clave").completar("", "x", RespuestaSugerida.class))
				.isInstanceOf(RuntimeException.class);
		// Desde que el pedido llega: la primera llamada ademas carga el SDK, y eso no es la espera.
		assertThat(Duration.between(llegada, Instant.now())).isLessThan(Duration.ofSeconds(4));
	}

	@Test
	void sinClaveQuedaDeshabilitado() {
		assertThat(proveedor("").habilitado()).isFalse();
	}

	private ClaudeProveedor proveedor(String clave) {
		return new ClaudeProveedor(clave, "claude-opus-5-5", "http://localhost:" + servidor.getAddress().getPort(),
				Duration.ofSeconds(2));
	}
}
