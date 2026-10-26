package com.mediconecta.modulos.migracion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;
import com.mediconecta.modulos.flota.entity.EstadoBicicleta;
import com.mediconecta.modulos.flota.repository.BicicletaRepository;
import com.mediconecta.modulos.migracion.repository.MigracionRepository;

/**
 * POST /api/migraciones: ejecuta el archivo. Cada test corre en una transaccion que se
 * revierte al final (MockMvc atiende en el mismo hilo, asi que la escritura se suma a ella).
 */
@SpringBootTest(properties = {
		"app.superadmin-inicial.email=super@ejemplo.com",
		"app.superadmin-inicial.password=SuperClaveSegura2026" })
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@Transactional
class EjecutarMigracionTest {

	@Autowired private MockMvc mockMvc;
	@Autowired private BicicletaRepository bicicletaRepository;
	@Autowired private MigracionRepository migracionRepository;

	private String login(String email, String password) throws Exception {
		String cuerpo = mockMvc.perform(post("/api/auth/login")
				.header("X-Forwarded-For", "203.0.113.80")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		return JsonPath.read(cuerpo, "$.accessToken");
	}

	private String tokenSuper() throws Exception {
		return login("super@ejemplo.com", "SuperClaveSegura2026");
	}

	private ResultActions ejecutar(String token, String json) throws Exception {
		MockMultipartFile archivo = new MockMultipartFile("archivo", "flota.json", "application/json",
				json.getBytes(StandardCharsets.UTF_8));
		return mockMvc.perform(multipart("/api/migraciones").file(archivo).header("Authorization", "Bearer " + token));
	}

	private static String plantilla() throws Exception {
		return new ClassPathResource("migracion/plantilla-v1.json").getContentAsString(StandardCharsets.UTF_8);
	}

	@Test
	void ejecutaLaPlantillaYDejaLaAuditoria() throws Exception {
		ejecutar(tokenSuper(), plantilla())
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.migracion.estado").value("EXITOSA"))
				.andExpect(jsonPath("$.migracion.superadmin").value("super@ejemplo.com"))
				.andExpect(jsonPath("$.migracion.nombreArchivo").value("flota.json"))
				.andExpect(jsonPath("$.migracion.sha256").value(org.hamcrest.Matchers.matchesPattern("[0-9a-f]{64}")))
				.andExpect(jsonPath("$.migracion.planesCreados").value(1))
				.andExpect(jsonPath("$.migracion.estacionesCreadas").value(2))
				.andExpect(jsonPath("$.migracion.bicicletasCreadas").value(3))
				.andExpect(jsonPath("$.migracion.usuariosCreados").value(2))
				// Congreso no trae coordenadas y en los tests no hay API key de Google.
				.andExpect(jsonPath("$.advertencias[*].ruta").value(hasItem("estaciones[1].direccion")))
				// Las de la revision ("se va a crear 1 cuenta ADMIN") ya se vieron antes: no se repiten.
				.andExpect(jsonPath("$.advertencias[*].ruta").value(org.hamcrest.Matchers.not(hasItem("usuarios"))));

		assertThat(bicicletaRepository.findByCodigo("BF-0003").orElseThrow().getEstado())
				.isEqualTo(EstadoBicicleta.DISPONIBLE);
	}

	@Test
	void elMismoArchivoNoSeEjecutaDosVeces() throws Exception {
		String token = tokenSuper();
		ejecutar(token, plantilla()).andExpect(status().isCreated());

		ejecutar(token, plantilla())
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value(containsString("ya se migro")));
	}

	@Test
	void conErroresResponde422ConElReporteYNoEscribeNada() throws Exception {
		long antes = migracionRepository.count();

		ejecutar(tokenSuper(), """
				{"version":1,
				 "estaciones":[{"codigo":"E1","nombre":"Valida","direccion":"B","capacidad":2}],
				 "bicicletas":[{"codigo":"Z-1","estacion":"NO-EXISTE"}]}
				""")
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.valido").value(false))
				.andExpect(jsonPath("$.errores[0].ruta").value("bicicletas[0].estacion"));

		assertThat(bicicletaRepository.findByCodigo("Z-1")).isEmpty();
		// Un archivo invalido no es una migracion: no deja registro.
		assertThat(migracionRepository.count()).isEqualTo(antes);
	}

	@Test
	void elHistorialMuestraLaUltimaPrimero() throws Exception {
		String token = tokenSuper();
		ejecutar(token, plantilla()).andExpect(status().isCreated());

		mockMvc.perform(get("/api/migraciones").header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].empresa").value("BiciFlota SA"))
				.andExpect(jsonPath("$[0].estado").value("EXITOSA"));
	}

	@Test
	void unAdminNoEjecutaNiVeElHistorial() throws Exception {
		String token = login("admin@mediconecta.com", "admin1234");

		ejecutar(token, plantilla()).andExpect(status().isForbidden());
		mockMvc.perform(get("/api/migraciones").header("Authorization", "Bearer " + token))
				.andExpect(status().isForbidden());
	}
}
