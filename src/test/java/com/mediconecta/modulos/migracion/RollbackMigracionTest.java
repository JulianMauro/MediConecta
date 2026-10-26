package com.mediconecta.modulos.migracion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;
import com.mediconecta.modulos.estacion.repository.EstacionRepository;
import com.mediconecta.modulos.estacion.service.GeocodingService;
import com.mediconecta.modulos.migracion.entity.EstadoMigracion;
import com.mediconecta.modulos.migracion.entity.Migracion;
import com.mediconecta.modulos.migracion.repository.MigracionRepository;
import com.mediconecta.modulos.usuario.entity.Rol;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;

/**
 * Todo o nada. Simula la carrera que la validacion no puede ver: entre que se reviso el
 * archivo y se escribe, alguien registra un usuario con el mismo email. La escritura
 * falla en el ultimo modulo (usuarios) y tiene que revertir tambien lo que ya habia
 * escrito (la estacion).
 *
 * Sin @Transactional a proposito: hay que ver el rollback real, no el del test.
 */
@SpringBootTest(properties = {
		"app.superadmin-inicial.email=super@ejemplo.com",
		"app.superadmin-inicial.password=SuperClaveSegura2026" })
@AutoConfigureMockMvc
@ActiveProfiles("h2")
class RollbackMigracionTest {

	private static final String EMAIL_EN_CARRERA = "carrera.rollback@ejemplo.com";
	private static final String ESTACION = "Estacion del test de rollback";

	@Autowired private MockMvc mockMvc;
	@Autowired private UsuarioRepository usuarioRepository;
	@Autowired private EstacionRepository estacionRepository;
	@Autowired private MigracionRepository migracionRepository;

	/** El geocoding corre justo despues de validar y antes de escribir: es el hueco de la carrera. */
	@MockitoBean private GeocodingService geocodingService;

	@AfterEach
	void limpiar() {
		migracionRepository.findAll().stream()
				.filter(m -> "rollback.json".equals(m.getNombreArchivo()))
				.forEach(migracionRepository::delete);
		usuarioRepository.findByEmail(EMAIL_EN_CARRERA).ifPresent(usuarioRepository::delete);
	}

	@Test
	void siFallaElUltimoModuloNoQuedaNadaYSeRegistraElFallo() throws Exception {
		when(geocodingService.geocodificar(anyString())).thenAnswer(invocacion -> {
			usuarioRepository.save(new Usuario("Se", "Adelanto", EMAIL_EN_CARRERA, "hash", null, null, Rol.CLIENTE));
			return Optional.empty();
		});

		String json = """
				{"version":1,
				 "estaciones":[{"codigo":"R1","nombre":"%s","direccion":"Sin coordenadas 123","capacidad":2}],
				 "usuarios":[{"nombre":"A","apellido":"B","email":"%s","rol":"CLIENTE",
				              "passwordHash":"$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy"}]}
				""".formatted(ESTACION, EMAIL_EN_CARRERA);

		mockMvc.perform(multipart("/api/migraciones")
				.file(new MockMultipartFile("archivo", "rollback.json", "application/json",
						json.getBytes(StandardCharsets.UTF_8)))
				.header("Authorization", "Bearer " + tokenSuper()))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value(containsString("ya existe en la base")))
				// El mensaje es propio: no repite el email que choco.
				.andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.not(containsString(EMAIL_EN_CARRERA))));

		// La estacion se habia escrito antes que el usuario: tiene que haberse revertido.
		assertThat(estacionRepository.findAll()).noneMatch(e -> ESTACION.equals(e.getNombre()));

		List<Migracion> registradas = migracionRepository.findAll().stream()
				.filter(m -> "rollback.json".equals(m.getNombreArchivo()))
				.toList();
		assertThat(registradas).singleElement().satisfies(m -> {
			assertThat(m.getEstado()).isEqualTo(EstadoMigracion.FALLIDA);
			assertThat(m.getEstacionesCreadas()).isZero();
			assertThat(m.getMotivoFallo()).contains("ya existe en la base");
		});
	}

	private String tokenSuper() throws Exception {
		String cuerpo = mockMvc.perform(post("/api/auth/login")
				.header("X-Forwarded-For", "203.0.113.90")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"super@ejemplo.com\",\"password\":\"SuperClaveSegura2026\"}"))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		return JsonPath.read(cuerpo, "$.accessToken");
	}
}
