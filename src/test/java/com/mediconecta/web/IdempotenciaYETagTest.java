package com.mediconecta.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.mediconecta.modulos.estacion.entity.Estacion;
import com.mediconecta.modulos.estacion.repository.EstacionRepository;
import com.mediconecta.modulos.tickets.repository.TicketRepository;
import com.mediconecta.modulos.usuario.entity.Rol;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;
import com.mediconecta.seguridad.jwt.JwtTokenProvider;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
class IdempotenciaYETagTest {

	private static final String TICKET = "{\"categoria\":\"OTRO\",\"motivo\":\"no anda el freno\"}";

	@Autowired
	private MockMvc mvc;
	@Autowired
	private JwtTokenProvider tokens;
	@Autowired
	private UsuarioRepository usuarios;
	@Autowired
	private TicketRepository tickets;
	@Autowired
	private EstacionRepository estaciones;

	private Usuario cliente;
	private String clave;

	@BeforeEach
	void preparar() {
		cliente = usuario(Rol.CLIENTE);
		clave = UUID.randomUUID().toString();
	}

	@Test
	void repetirElPedidoConLaMismaClaveCreaUnSoloTicketYDaLaMismaRespuesta() throws Exception {
		String primera = crearTicket(cliente, clave, TICKET).andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		String segunda = crearTicket(cliente, clave, TICKET).andExpect(status().isCreated())
				.andExpect(header().string("Idempotency-Replayed", "true"))
				.andReturn().getResponse().getContentAsString();

		assertThat(segunda).isEqualTo(primera);
		assertThat(tickets.findByUsuarioIdOrderByFechaCreacionDesc(cliente.getId())).hasSize(1);
	}

	@Test
	void laMismaClaveConOtrosDatosDa422() throws Exception {
		crearTicket(cliente, clave, TICKET).andExpect(status().isCreated());

		crearTicket(cliente, clave, TICKET.replace("freno", "timbre")).andExpect(status().isUnprocessableContent());

		assertThat(tickets.findByUsuarioIdOrderByFechaCreacionDesc(cliente.getId())).hasSize(1);
	}

	@Test
	void laMismaClaveDeOtroUsuarioEsOtroPedido() throws Exception {
		Usuario otro = usuario(Rol.CLIENTE);
		crearTicket(cliente, clave, TICKET).andExpect(status().isCreated());

		crearTicket(otro, clave, TICKET).andExpect(status().isCreated())
				.andExpect(header().doesNotExist("Idempotency-Replayed"))
				.andExpect(jsonPath("$.usuarioId").value(otro.getId()));
	}

	@Test
	void unErrorNoQuedaGuardadoYSePuedeCorregirYReintentar() throws Exception {
		crearTicket(cliente, clave, "{\"categoria\":\"OTRO\",\"motivo\":\"\"}").andExpect(status().isBadRequest());

		crearTicket(cliente, clave, TICKET).andExpect(status().isCreated());
	}

	@Test
	void editarConUnETagViejoDa412YNoPisaElCambioAnterior() throws Exception {
		Usuario admin = usuario(Rol.ADMIN);
		Long id = estaciones.save(new Estacion("Original", "Calle 1", -34.6, -58.4, 4)).getId();
		String etag = mvc.perform(get("/api/estaciones/" + id).header("Authorization", bearer(admin)))
				.andExpect(status().isOk()).andReturn().getResponse().getHeader("ETag");

		editar(admin, id, etag, "Primera edicion").andExpect(status().isOk());
		editar(admin, id, etag, "Segunda edicion").andExpect(status().isPreconditionFailed())
				.andExpect(jsonPath("$.status").value(412));

		assertThat(estaciones.findById(id)).get().extracting(Estacion::getNombre).isEqualTo("Primera edicion");
	}

	@Test
	void conElETagQueDevolvioLaEdicionSePuedeSeguirEditando() throws Exception {
		Usuario admin = usuario(Rol.ADMIN);
		Long id = estaciones.save(new Estacion("Original", "Calle 1", -34.6, -58.4, 4)).getId();

		String etag = editar(admin, id, "\"0\"", "Uno").andExpect(status().isOk()).andReturn().getResponse().getHeader("ETag");

		editar(admin, id, etag, "Dos").andExpect(status().isOk());
	}

	private ResultActions editar(Usuario admin, Long id, String etag, String nombre) throws Exception {
		return mvc.perform(put("/api/estaciones/" + id).header("Authorization", bearer(admin)).header("If-Match", etag)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"nombre\":\"" + nombre + "\",\"direccion\":\"Calle 1\",\"capacidad\":4}"));
	}

	private ResultActions crearTicket(Usuario usuario, String clave, String cuerpo) throws Exception {
		return mvc.perform(post("/api/tickets").header("Authorization", bearer(usuario)).header("Idempotency-Key", clave)
				.contentType(MediaType.APPLICATION_JSON).content(cuerpo));
	}

	private String bearer(Usuario usuario) {
		return "Bearer " + tokens.generarAccessToken(usuario);
	}

	private Usuario usuario(Rol rol) {
		String unico = UUID.randomUUID().toString().substring(0, 8);
		return usuarios.save(new Usuario("Juana", "Perez", unico + "@ejemplo.com", "hash", unico, "111", rol));
	}
}
