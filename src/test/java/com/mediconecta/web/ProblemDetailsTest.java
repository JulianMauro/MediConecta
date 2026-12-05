package com.mediconecta.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.mediconecta.modulos.usuario.entity.Rol;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;
import com.mediconecta.seguridad.jwt.JwtTokenProvider;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/** Todo error sale como Problem Details, y todo token que no sea nuestro y vigente da 401. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
class ProblemDetailsTest {

	@Autowired
	private MockMvc mvc;
	@Autowired
	private JwtTokenProvider tokens;
	@Autowired
	private UsuarioRepository usuarios;
	@Value("${app.jwt.secret}")
	private String secreto;

	private Usuario cliente;
	private String token;

	@BeforeEach
	void crearCliente() {
		String unico = UUID.randomUUID().toString().substring(0, 8);
		cliente = usuarios.save(new Usuario("Juana", "Perez", unico + "@ejemplo.com", "hash", unico, "111", Rol.CLIENTE));
		token = tokens.generarAccessToken(cliente);
	}

	@Test
	void sinTokenDa401() throws Exception {
		esProblema(mvc.perform(get("/api/viajes")), 401, "hace falta iniciar sesion");
	}

	@Test
	void sinPermisoDa403() throws Exception {
		esProblema(conToken(token, "/api/usuarios"), 403, "tu usuario no tiene permiso para esta operacion");
	}

	@Test
	void unRecursoQueNoExisteDa404ConElMotivoDelNegocio() throws Exception {
		esProblema(conToken(token, "/api/viajes/actual"), 404, "no tenes un viaje en curso");
	}

	@Test
	void unaRutaInexistenteDa404() throws Exception {
		esProblema(conToken(token, "/api/no-existe"), 404, "no existe esa direccion");
	}

	@Test
	void unJsonRotoDa400SinDetallesInternos() throws Exception {
		esProblema(mvc.perform(post("/api/tickets").header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON).content("{\"categoria\":")), 400,
				"el cuerpo del pedido no es un JSON valido");
	}

	@Test
	void laFuerzaBrutaDa429ConRetryAfter() throws Exception {
		String login = "{\"email\":\"nadie@ejemplo.com\",\"password\":\"incorrecta\"}";
		ResultActions ultimo = null;
		for (int i = 0; i <= 5; i++) {
			ultimo = mvc.perform(post("/api/auth/login").header("X-Forwarded-For", "203.0.113.77")
					.contentType(MediaType.APPLICATION_JSON).content(login));
		}
		ultimo.andExpect(status().isTooManyRequests())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(header().exists("Retry-After"))
				.andExpect(jsonPath("$.status").value(429));
	}

	@Test
	void unTokenValidoEntra() throws Exception {
		conToken(token, "/api/viajes").andExpect(status().isOk());
	}

	@Test
	void unTokenVencidoDa401() throws Exception {
		conToken(firmar(secreto, "peoplebikes", -1_000), "/api/viajes").andExpect(status().isUnauthorized());
	}

	@Test
	void unTokenDeOtroEmisorDa401AunqueLaFirmaSeaCorrecta() throws Exception {
		conToken(firmar(secreto, "otro-sistema", 60_000), "/api/viajes").andExpect(status().isUnauthorized());
	}

	@Test
	void unTokenFirmadoConOtraClaveDa401() throws Exception {
		conToken(firmar("x".repeat(64), "peoplebikes", 60_000), "/api/viajes").andExpect(status().isUnauthorized());
	}

	/** El mismo armado, con todo en regla, tiene que entrar: si no, los tres tests de arriba no probarian nada. */
	@Test
	void elTokenArmadoEnElTestEsValidoSiTodoEstaEnRegla() throws Exception {
		conToken(firmar(secreto, "peoplebikes", 60_000), "/api/viajes").andExpect(status().isOk());
	}

	private String firmar(String clave, String emisor, long duraMs) {
		SecretKey key = Keys.hmacShaKeyFor(clave.getBytes(StandardCharsets.UTF_8));
		return Jwts.builder().issuer(emisor).subject(cliente.getId().toString()).claim("tipo", "access")
				.expiration(new Date(System.currentTimeMillis() + duraMs)).signWith(key, Jwts.SIG.HS512).compact();
	}

	private ResultActions conToken(String jwt, String ruta) throws Exception {
		return mvc.perform(get(ruta).header("Authorization", "Bearer " + jwt));
	}

	private static void esProblema(ResultActions resultado, int estado, String detalle) throws Exception {
		resultado.andExpect(status().is(estado))
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.status").value(estado))
				.andExpect(jsonPath("$.title").isNotEmpty())
				.andExpect(jsonPath("$.detail").value(detalle));
	}
}
