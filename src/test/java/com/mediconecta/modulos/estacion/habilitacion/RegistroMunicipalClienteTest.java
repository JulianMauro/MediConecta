package com.mediconecta.modulos.estacion.habilitacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import javax.xml.XMLConstants;
import javax.xml.transform.dom.DOMSource;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.w3c.dom.Document;
import org.w3c.dom.Node;

import com.sun.net.httpserver.HttpServer;

/**
 * El cliente SOAP contra un servidor HTTP de verdad que contesta lo mismo que el simulador
 * (docker/legado/respuestas), mas los casos que un sistema ajeno podria llegar a mandar.
 */
class RegistroMunicipalClienteTest {

	private static final Path LEGADO = Path.of("docker", "legado");

	private HttpServer servidor;
	private RegistroMunicipalCliente cliente;
	private final AtomicInteger llamadas = new AtomicInteger();
	private volatile int estado = 200;
	private volatile String respuesta = "";
	private volatile Duration demora = Duration.ZERO;

	@BeforeEach
	void levantar() throws IOException {
		servidor = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
		servidor.setExecutor(Executors.newCachedThreadPool());
		servidor.createContext("/", pedido -> {
			llamadas.incrementAndGet();
			try {
				Thread.sleep(demora.toMillis());
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			byte[] cuerpo = respuesta.getBytes(StandardCharsets.UTF_8);
			pedido.sendResponseHeaders(estado, cuerpo.length);
			pedido.getResponseBody().write(cuerpo);
			pedido.close();
		});
		servidor.start();
		cliente = new RegistroMunicipalCliente("http://localhost:" + servidor.getAddress().getPort() + "/habilitaciones");
	}

	@AfterEach
	void bajar() {
		servidor.stop(0);
	}

	@Test
	void unaRespuestaValidaSeTraduce() throws IOException {
		respuesta = habilitada();

		assertThat(cliente.consultar("Calle 1")).isEqualTo(new Habilitacion("EX-00042", LocalDate.of(2027, 12, 1)));
	}

	@Test
	void elFaultDeNegocioDa422ConElMotivo() throws IOException {
		estado = 500;
		respuesta = leer("rechazada");

		ResponseStatusException error = consultaFallida();

		assertThat(error.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
		assertThat(error.getReason()).contains("zona protegida");
	}

	@Test
	void elFaultTecnicoDa502SinMostrarSuContenido() throws IOException {
		estado = 500;
		respuesta = leer("error-tecnico");

		ResponseStatusException error = consultaFallida();

		assertThat(error.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
		assertThat(error.getReason()).doesNotContain("ORA", "padron01", "java");
	}

	/** XXE: si el parser procesara la entidad, el expediente traeria el contenido de un archivo del servidor. */
	@Test
	void unaRespuestaConEntidadesExternasSeRechaza() throws IOException {
		String archivo = Path.of("pom.xml").toUri().toString();
		respuesta = habilitada().replace("<soap:Envelope",
				"<!DOCTYPE x [<!ENTITY robo SYSTEM \"" + archivo + "\">]>\n<soap:Envelope").replace("EX-00042", "&robo;");

		assertThat(consultaFallida().getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "esto no es xml", "<vacio/>" })
	void unaRespuestaQueNoCumpleElContratoDa502(String cuerpo) {
		respuesta = cuerpo;

		assertThat(consultaFallida().getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
	}

	@Test
	void siNoRespondeEnCincoSegundosDa503() {
		demora = Duration.ofSeconds(8);
		Instant inicio = Instant.now();

		ResponseStatusException error = consultaFallida();

		assertThat(error.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
		assertThat(Duration.between(inicio, Instant.now())).isBetween(Duration.ofSeconds(4), Duration.ofSeconds(7));
	}

	@Test
	void despuesDeTresFallosSeguidosDejaDeLlamar() throws IOException {
		estado = 500;
		respuesta = leer("error-tecnico");
		for (int i = 0; i < 3; i++) {
			consultaFallida();
		}

		ResponseStatusException error = consultaFallida();

		assertThat(error.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
		assertThat(llamadas).hasValue(3);
	}

	/** Prueba de contrato: lo que se manda y lo que contesta el simulador cumplen el WSDL publicado. */
	@Test
	void losMensajesCumplenElWsdl() throws Exception {
		Schema contrato = esquemaDelWsdl();

		for (String mensaje : new String[] { RegistroMunicipalCliente.pedido("Av. <San> Martin & 9 de Julio"), habilitada(),
				leer("rechazada") }) {
			Document xml = XmlSeguro.leer(mensaje.getBytes(StandardCharsets.UTF_8));
			Node contenido = primero(xml, RegistroMunicipalCliente.ESPACIO, "*");
			assertThatCode(() -> contrato.newValidator().validate(new DOMSource(contenido))).doesNotThrowAnyException();
		}
	}

	private static Schema esquemaDelWsdl() throws Exception {
		Document wsdl = XmlSeguro.leer(Files.readAllBytes(LEGADO.resolve("habilitaciones.wsdl")));
		return SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI)
				.newSchema(new DOMSource(primero(wsdl, XMLConstants.W3C_XML_SCHEMA_NS_URI, "schema")));
	}

	private static Node primero(Document xml, String espacio, String etiqueta) {
		return xml.getElementsByTagNameNS(espacio, etiqueta).item(0);
	}

	private ResponseStatusException consultaFallida() {
		return catchThrowableOfType(ResponseStatusException.class, () -> cliente.consultar("Calle 1"));
	}

	private static String habilitada() throws IOException {
		return leer("habilitada").replace("{{expediente}}", "EX-00042").replace("{{vence}}", "2027-12-01");
	}

	private static String leer(String nombre) throws IOException {
		return Files.readString(LEGADO.resolve("respuestas").resolve(nombre + ".xml"));
	}
}
