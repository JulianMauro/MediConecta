package com.mediconecta.seguridad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.access.hierarchicalroles.RoleHierarchy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

/**
 * SUPERADMIN hereda todo lo de ADMIN, y nadie lo puede crear, asignar, editar ni dar de
 * baja desde el panel: si se pudiera, cualquier ADMIN se auto-escalaria.
 */
@SpringBootTest(properties = {
		"app.superadmin-inicial.email=super@ejemplo.com",
		"app.superadmin-inicial.password=SuperClaveSegura2026" })
@AutoConfigureMockMvc
@ActiveProfiles("h2")
class RolSuperadminTest {

	private static final String SUPER_EMAIL = "super@ejemplo.com";
	private static final String SUPER_PASSWORD = "SuperClaveSegura2026";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private RoleHierarchy roleHierarchy;

	private String login(String email, String password) throws Exception {
		String cuerpo = mockMvc.perform(post("/api/auth/login")
				.header("X-Forwarded-For", "203.0.113.60")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		return JsonPath.read(cuerpo, "$.accessToken");
	}

	private String tokenAdmin() throws Exception {
		return login("admin@mediconecta.com", "admin1234");
	}

	private String tokenSuper() throws Exception {
		return login(SUPER_EMAIL, SUPER_PASSWORD);
	}

	private Integer idDe(String email) throws Exception {
		String cuerpo = mockMvc.perform(get("/api/usuarios").header("Authorization", "Bearer " + tokenAdmin()))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		List<Integer> ids = JsonPath.read(cuerpo, "$[?(@.email == '%s')].id".formatted(email));
		return ids.get(0);
	}

	private static String alta(String email, String rol) {
		return """
				{"nombre":"Test","apellido":"Super","email":"%s","password":"ClaveSegura12345","rol":"%s"}
				""".formatted(email, rol);
	}

	private static String edicion(String rol) {
		return """
				{"nombre":"Editado","apellido":"Test","rol":"%s"}
				""".formatted(rol);
	}

	@Test
	void elSuperadminEntraALoQueExigeAdmin() throws Exception {
		String token = tokenSuper();

		mockMvc.perform(get("/api/usuarios").header("Authorization", "Bearer " + token))
				.andExpect(status().isOk());
		// Chequeo a mano en UsuarioService (no @PreAuthorize): ver los datos de otro usuario.
		mockMvc.perform(get("/api/usuarios/" + idDe("admin@mediconecta.com"))
				.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk());
	}

	@Test
	void laJerarquiaNoVaParaArriba() {
		assertThat(alcanzables("ROLE_SUPERADMIN")).contains("ROLE_ADMIN");
		assertThat(alcanzables("ROLE_ADMIN")).doesNotContain("ROLE_SUPERADMIN");
		assertThat(alcanzables("ROLE_CLIENTE")).containsExactly("ROLE_CLIENTE");
	}

	private List<String> alcanzables(String rol) {
		return roleHierarchy.getReachableGrantedAuthorities(List.of(new SimpleGrantedAuthority(rol))).stream()
				.map(GrantedAuthority::getAuthority)
				.toList();
	}

	@Test
	void niUnAdminNiUnSuperadminCreanSuperadmins() throws Exception {
		for (String token : List.of(tokenAdmin(), tokenSuper())) {
			mockMvc.perform(post("/api/usuarios")
					.header("Authorization", "Bearer " + token)
					.contentType(MediaType.APPLICATION_JSON)
					.content(alta("escalada@ejemplo.com", "SUPERADMIN")))
					.andExpect(status().isForbidden());
		}
	}

	@Test
	void unAdminNoSePuedeAsignarSuperadminEditando() throws Exception {
		String token = tokenAdmin();
		Integer idAdmin = idDe("admin@mediconecta.com");

		mockMvc.perform(put("/api/usuarios/" + idAdmin)
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(edicion("SUPERADMIN")))
				.andExpect(status().isForbidden());
	}

	@Test
	void unAdminNoEditaNiDaDeBajaAlSuperadmin() throws Exception {
		String token = tokenAdmin();
		Integer idSuper = idDe(SUPER_EMAIL);

		mockMvc.perform(put("/api/usuarios/" + idSuper)
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(edicion("CLIENTE")))
				.andExpect(status().isForbidden());

		mockMvc.perform(delete("/api/usuarios/" + idSuper).header("Authorization", "Bearer " + token))
				.andExpect(status().isForbidden());

		// Sigue entrando: no quedo degradado ni desactivado.
		tokenSuper();
	}
}
