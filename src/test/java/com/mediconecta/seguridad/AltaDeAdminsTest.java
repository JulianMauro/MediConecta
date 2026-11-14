package com.mediconecta.seguridad;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

/**
 * Solo un ADMIN crea otros ADMIN: el registro publico no puede autoasignarse el rol,
 * un CLIENTE no llega al alta del panel, y al admin nuevo se le exige password fuerte.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
class AltaDeAdminsTest {

	@Autowired
	private MockMvc mockMvc;

	private String login(String email, String password) throws Exception {
		String cuerpo = mockMvc.perform(post("/api/auth/login")
				.header("X-Forwarded-For", "203.0.113.50")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		return JsonPath.read(cuerpo, "$.accessToken");
	}

	private static String alta(String email, String password, String rol) {
		return """
				{"nombre":"Test","apellido":"Seguridad","email":"%s","password":"%s","rol":"%s"}
				""".formatted(email, password, rol);
	}

	@Test
	void elRegistroPublicoIgnoraElRolAdmin() throws Exception {
		mockMvc.perform(post("/api/auth/register")
				.contentType(MediaType.APPLICATION_JSON)
				.content(alta("intruso@ejemplo.com", "password123", "ADMIN")))
				.andExpect(status().is2xxSuccessful())
				.andExpect(jsonPath("$.usuario.rol").value("CLIENTE"));
	}

	@Test
	void unClienteNoPuedeCrearUsuarios() throws Exception {
		mockMvc.perform(post("/api/auth/register")
				.contentType(MediaType.APPLICATION_JSON)
				.content(alta("cliente-alta@ejemplo.com", "password123", "CLIENTE")))
				.andExpect(status().is2xxSuccessful());
		String token = login("cliente-alta@ejemplo.com", "password123");

		mockMvc.perform(post("/api/usuarios")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(alta("otro-admin@ejemplo.com", "ClaveSegura12345", "ADMIN")))
				.andExpect(status().isForbidden());
	}

	@Test
	void sinTokenNoSeCreanUsuarios() throws Exception {
		mockMvc.perform(post("/api/usuarios")
				.contentType(MediaType.APPLICATION_JSON)
				.content(alta("anonimo@ejemplo.com", "ClaveSegura12345", "ADMIN")))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void unAdminCreaOtroAdminSoloConPasswordFuerte() throws Exception {
		String token = login("admin@mediconecta.com", "admin1234");

		mockMvc.perform(post("/api/usuarios")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(alta("admin-debil@ejemplo.com", "corta123", "ADMIN")))
				.andExpect(status().isBadRequest());

		mockMvc.perform(post("/api/usuarios")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(alta("admin-nuevo@ejemplo.com", "ClaveSegura12345", "ADMIN")))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.rol").value("ADMIN"))
				.andExpect(jsonPath("$.password").doesNotExist());
	}
}
