package com.mediconecta.mensajeria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.io.File;
import java.net.ServerSocket;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.apache.activemq.broker.BrokerService;
import org.apache.activemq.store.kahadb.KahaDBPersistenceAdapter;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jms.core.JmsTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

import com.mediconecta.mensajeria.muertos.ColaMuertosService;
import com.mediconecta.mensajeria.muertos.MensajeMuerto;
import com.mediconecta.mensajeria.salida.BandejaSalida;
import com.mediconecta.modulos.notificacion.repository.NotificacionRepository;
import com.mediconecta.modulos.tickets.dto.TicketRequest;
import com.mediconecta.modulos.tickets.entity.CategoriaTicket;
import com.mediconecta.modulos.tickets.repository.TicketRepository;
import com.mediconecta.modulos.tickets.service.TicketService;
import com.mediconecta.modulos.usuario.entity.Rol;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;
import com.mediconecta.modulos.viaje.messaging.ViajeFinalizadoEvento;
import com.mediconecta.modulos.viaje.service.EstadisticaViajesService;

/**
 * Los escenarios de mensajeria del Eje C, contra un ActiveMQ de verdad (embebido, con su
 * almacen en disco) que el test apaga y prende.
 */
@SpringBootTest(properties = {
		"spring.datasource.url=jdbc:h2:mem:resiliencia;DB_CLOSE_DELAY=-1",
		"spring.jms.listener.auto-startup=true",
		"app.mensajeria.salida.activa=true",
		"app.mensajeria.salida.intervalo-ms=100" })
@ActiveProfiles("h2")
@DirtiesContext
class ResilienciaMensajeriaTest {

	private static final Duration ESPERA = Duration.ofSeconds(40);

	@TempDir
	static Path datos;
	private static int puerto;
	private static BrokerService broker;

	@Autowired
	private TicketService ticketService;
	@Autowired
	private TicketRepository ticketRepository;
	@Autowired
	private UsuarioRepository usuarioRepository;
	@Autowired
	private NotificacionRepository notificacionRepository;
	@Autowired
	private EstadisticaViajesService estadisticas;
	@Autowired
	private BandejaSalida bandejaSalida;
	@Autowired
	private ColaMuertosService muertos;
	@Autowired
	private JmsTemplate jmsTemplate;
	@Autowired
	private TransactionTemplate transaccion;

	private Long usuarioId;

	@DynamicPropertySource
	static void arrancarBroker(DynamicPropertyRegistry registry) throws Exception {
		try (ServerSocket libre = new ServerSocket(0)) {
			puerto = libre.getLocalPort();
		}
		prender();
		registry.add("spring.activemq.broker-url", () -> "tcp://localhost:" + puerto);
	}

	private static void prender() throws Exception {
		KahaDBPersistenceAdapter almacen = new KahaDBPersistenceAdapter();
		almacen.setDirectory(new File(datos.toFile(), "kahadb"));
		broker = new BrokerService();
		broker.setUseJmx(false);
		broker.setPersistenceAdapter(almacen);
		broker.addConnector("tcp://localhost:" + puerto);
		broker.start();
		broker.waitUntilStarted();
	}

	private static void apagar() throws Exception {
		broker.stop();
		broker.waitUntilStopped();
	}

	@AfterAll
	static void cerrar() throws Exception {
		apagar();
	}

	@BeforeEach
	void crearUsuario() {
		String unico = UUID.randomUUID().toString().substring(0, 8);
		usuarioId = usuarioRepository.save(
				new Usuario("Juana", "Perez", unico + "@ejemplo.com", "hash", unico, "111", Rol.CLIENTE)).getId();
	}

	@Test
	void conElBrokerApagadoElTicketSeCreaYElAvisoLlegaCuandoVuelve() throws Exception {
		apagar();
		Instant inicio = Instant.now();

		Long ticketId = ticketService.crear(usuarioId, new TicketRequest(null, CategoriaTicket.OTRO, "broker caido")).id();

		assertThat(Duration.between(inicio, Instant.now())).as("el usuario no espera al broker").isLessThan(Duration.ofSeconds(2));
		assertThat(ticketRepository.findById(ticketId)).get()
				.satisfies(t -> assertThat(t.getFechaNotificacionAdmin()).isNull());

		prender();

		await().atMost(ESPERA).untilAsserted(() -> assertThat(ticketRepository.findById(ticketId)).get()
				.satisfies(t -> assertThat(t.getFechaNotificacionAdmin()).isNotNull()));
	}

	@Test
	void unViajeFinalizadoLeLlegaALosDosSuscriptoresDelTopico() {
		publicarViaje(12);

		await().atMost(ESPERA).untilAsserted(() -> {
			assertThat(estadisticas.obtener(usuarioId).minutos()).isEqualTo(12);
			assertThat(notificacionRepository.findByUsuarioIdAndLeidaFalse(usuarioId)).hasSize(1);
		});
	}

	@Test
	void unMensajeRepetidoSeProcesaUnaSolaVez() {
		String cuerpo = "{\"viajeId\":1,\"usuarioId\":" + usuarioId + ",\"minutos\":7,\"fechaFin\":\"2026-12-01T10:00:00Z\"}";
		String id = UUID.randomUUID().toString();
		enviarAlTopico(cuerpo, id);
		enviarAlTopico(cuerpo, id);
		// Un tercero distinto marca que los dos anteriores ya pasaron (el topico respeta el orden).
		publicarViaje(100);

		await().atMost(ESPERA).untilAsserted(() -> assertThat(estadisticas.obtener(usuarioId).minutos()).isGreaterThanOrEqualTo(100));
		assertThat(estadisticas.obtener(usuarioId).minutos()).isEqualTo(107);
		assertThat(estadisticas.obtener(usuarioId).viajes()).isEqualTo(2);
	}

	@Test
	void unMensajeInvalidoTerminaEnLaColaDeMuertosYSePuedeReprocesar() {
		String cuerpo = "esto no es json " + UUID.randomUUID();
		jmsTemplate.send("tickets.nuevos", session -> {
			var mensaje = session.createTextMessage(cuerpo);
			mensaje.setStringProperty("_tipo", "com.mediconecta.modulos.tickets.messaging.TicketMensaje");
			return mensaje;
		});

		MensajeMuerto muerto = await().atMost(ESPERA).until(() -> muertos.listar().stream()
				.filter(m -> cuerpo.equals(m.cuerpo())).findFirst().orElse(null), m -> m != null);
		assertThat(muerto.destinoOriginal()).isEqualTo("queue://tickets.nuevos");
		assertThat(muerto.causa()).isNotBlank();

		muertos.reprocesar(muerto.id());

		// Sigue siendo invalido: vuelve a fallar y reaparece, ahora como un mensaje nuevo.
		await().atMost(ESPERA).until(() -> muertos.listar().stream()
				.anyMatch(m -> cuerpo.equals(m.cuerpo()) && !m.id().equals(muerto.id())));
	}

	private void publicarViaje(long minutos) {
		transaccion.executeWithoutResult(estado -> bandejaSalida.aTopico("viaje.eventos",
				new ViajeFinalizadoEvento(1L, usuarioId, minutos, Instant.now())));
	}

	private void enviarAlTopico(String cuerpo, String idMensaje) {
		JmsTemplate topico = new JmsTemplate(jmsTemplate.getConnectionFactory());
		topico.setPubSubDomain(true);
		topico.send("viaje.eventos", session -> {
			var mensaje = session.createTextMessage(cuerpo);
			mensaje.setStringProperty("_tipo", ViajeFinalizadoEvento.class.getName());
			mensaje.setStringProperty("idMensaje", idMensaje);
			return mensaje;
		});
	}
}
