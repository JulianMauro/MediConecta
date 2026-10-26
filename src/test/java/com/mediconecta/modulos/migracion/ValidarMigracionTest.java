package com.mediconecta.modulos.migracion;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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

import com.jayway.jsonpath.JsonPath;

/**
 * POST /api/migraciones/validar: dry-run del archivo. Detecta los modulos que vinieron,
 * junta todos los errores con su ruta y no escribe nada.
 */
@SpringBootTest(properties = {
		"app.superadmin-inicial.email=super@ejemplo.com",
		"app.superadmin-inicial.password=SuperClaveSegura2026",
		"app.migracion.max-filas=10" })
@AutoConfigureMockMvc
@ActiveProfiles("h2")
class ValidarMigracionTest {

	private static final String HASH = "$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy";

	@Autowired
	private MockMvc mockMvc;

	private String login(String email, String password) throws Exception {
		String cuerpo = mockMvc.perform(post("/api/auth/login")
				.header("X-Forwarded-For", "203.0.113.70")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		return JsonPath.read(cuerpo, "$.accessToken");
	}

	private ResultActions validar(String token, String json) throws Exception {
		MockMultipartFile archivo = new MockMultipartFile("archivo", "migracion.json", "application/json",
				json.getBytes(StandardCharsets.UTF_8));
		var request = multipart("/api/migraciones/validar").file(archivo);
		if (token != null) {
			request.header("Authorization", "Bearer " + token);
		}
		return mockMvc.perform(request);
	}

	private ResultActions validarComoSuper(String json) throws Exception {
		return validar(login("super@ejemplo.com", "SuperClaveSegura2026"), json).andExpect(status().isOk());
	}

	private static String usuario(String email, String rol) {
		return """
				{"nombre":"Ana","apellido":"Gomez","email":"%s","rol":"%s","passwordHash":"%s"}
				""".formatted(email, rol, HASH);
	}

	// --- acceso ---

	@Test
	void soloElSuperadminEntra() throws Exception {
		String json = "{\"version\":1,\"usuarios\":[]}";

		validar(null, json).andExpect(status().isUnauthorized());
		validar(login("admin@mediconecta.com", "admin1234"), json).andExpect(status().isForbidden());
		mockMvc.perform(get("/api/migraciones/plantilla")
				.header("Authorization", "Bearer " + login("admin@mediconecta.com", "admin1234")))
				.andExpect(status().isForbidden());
	}

	// --- deteccion de modulos ---

	@Test
	void laPlantillaEsValidaYTraeLosCuatroModulos() throws Exception {
		String plantilla = new ClassPathResource("migracion/plantilla-v1.json")
				.getContentAsString(StandardCharsets.UTF_8);

		validarComoSuper(plantilla)
				.andExpect(jsonPath("$.valido").value(true))
				.andExpect(jsonPath("$.empresa").value("BiciFlota SA"))
				.andExpect(jsonPath("$.modulos[*].modulo").value(
						org.hamcrest.Matchers.contains("PLANES", "ESTACIONES", "BICICLETAS", "USUARIOS")))
				.andExpect(jsonPath("$.modulos[1].filas").value(2))
				.andExpect(jsonPath("$.modulos[2].filas").value(3))
				.andExpect(jsonPath("$.errores").isEmpty());
	}

	@Test
	void detectaSoloLasSeccionesQueVinieron() throws Exception {
		validarComoSuper("{\"version\":1,\"usuarios\":[" + usuario("solo@ejemplo.com", "CLIENTE") + "]}")
				.andExpect(jsonPath("$.valido").value(true))
				.andExpect(jsonPath("$.modulos.length()").value(1))
				.andExpect(jsonPath("$.modulos[0].modulo").value("USUARIOS"))
				.andExpect(jsonPath("$.modulos[0].filas").value(1));
	}

	@Test
	void unaSeccionVaciaEsAdvertenciaYNingunaSeccionEsError() throws Exception {
		validarComoSuper("{\"version\":1,\"planes\":[]}")
				.andExpect(jsonPath("$.valido").value(true))
				.andExpect(jsonPath("$.advertencias[0].ruta").value("planes"));

		validarComoSuper("{\"version\":1,\"empresa\":\"X\"}")
				.andExpect(jsonPath("$.valido").value(false))
				.andExpect(jsonPath("$.errores[0].mensaje").value(containsString("ninguna seccion")));
	}

	// --- archivo ilegible ---

	@Test
	void unCampoMalEscritoEsErrorConSuRuta() throws Exception {
		validarComoSuper("""
				{"version":1,"estaciones":[{"codigo":"E1","nombre":"A","direccion":"B","capacidd":10}]}
				""")
				.andExpect(jsonPath("$.valido").value(false))
				.andExpect(jsonPath("$.errores[0].ruta").value("estaciones[0].capacidd"))
				.andExpect(jsonPath("$.errores[0].mensaje").value(containsString("campo desconocido")));
	}

	@Test
	void jsonRotoClaveRepetidaYTipoIncorrecto() throws Exception {
		validarComoSuper("{\"version\":1,\"planes\":[")
				.andExpect(jsonPath("$.valido").value(false))
				.andExpect(jsonPath("$.errores[0].mensaje").value(containsString("JSON valido")));

		validarComoSuper("""
				{"version":1,"estaciones":[{"codigo":"E1","nombre":"A","direccion":"B","capacidad":10,"capacidad":0}]}
				""")
				.andExpect(jsonPath("$.errores[0].mensaje").value(containsString("clave repetida")));

		validarComoSuper("""
				{"version":1,"planes":[{"nombre":"P","tipo":"ANUAL","tiempoPermitidoMinutos":1,"precio":1,
				"tarifaMinutoExtra":1,"viajesPorDia":1,"tiempoEsperaMinutos":0}]}
				""")
				.andExpect(jsonPath("$.errores[0].ruta").value("planes[0].tipo"))
				.andExpect(jsonPath("$.errores[0].mensaje").value(containsString("MENSUAL")));
	}

	@Test
	void losMensajesNoRepitenElValorLeido() throws Exception {
		validarComoSuper("""
				{"version":1,"usuarios":[{"nombre":"Ana","apellido":"G","email":"ana@ejemplo.com","rol":"dato-privado-123",
				"passwordHash":"x"}]}
				""")
				.andExpect(jsonPath("$.errores[0].ruta").value("usuarios[0].rol"))
				.andExpect(jsonPath("$.errores[0].mensaje").value(not(containsString("dato-privado-123"))));
	}

	// --- validacion de campos ---

	@Test
	void juntaTodosLosErroresConRutaYEnOrden() throws Exception {
		String bicis = new StringBuilder("[")
				.append("{\"codigo\":\"B0\",\"estacion\":\"E1\"},")
				.append("{\"codigo\":\"B1\",\"estacion\":\"E1\",\"estacionId\":4},")
				.append("{\"codigo\":\"B2\",\"estacion\":\"E1\"},")
				.append("{\"codigo\":\"\",\"estacion\":\"E1\"},")
				.append("{\"codigo\":\"B4\"}")
				.append("]").toString();

		String estacion = "[{\"codigo\":\"E1\",\"nombre\":\"A\",\"direccion\":\"B\",\"capacidad\":10}]";

		validarComoSuper("{\"version\":2,\"estaciones\":" + estacion + ",\"bicicletas\":" + bicis + ",\"usuarios\":["
				+ usuario("no-es-un-email", "SUPERADMIN") + "]}")
				.andExpect(jsonPath("$.valido").value(false))
				.andExpect(jsonPath("$.errores[*].ruta").value(org.hamcrest.Matchers.contains(
						"bicicletas[1].referenciaValida",
						"bicicletas[3].codigo",
						"bicicletas[4].referenciaValida",
						"usuarios[0].email",
						"usuarios[0].rolMigrable",
						"version")));
	}

	@Test
	void planSinVencimientoYCoordenadasAMedias() throws Exception {
		validarComoSuper("""
				{"version":1,
				 "estaciones":[{"codigo":"E1","nombre":"A","direccion":"B","capacidad":5,"latitud":-34.6}],
				 "usuarios":[{"nombre":"A","apellido":"B","email":"a@ejemplo.com","rol":"CLIENTE",
				              "passwordHash":"x","plan":"Mensual"}]}
				""")
				.andExpect(jsonPath("$.errores[*].ruta").value(hasItem("estaciones[0].coordenadasCompletas")))
				.andExpect(jsonPath("$.errores[*].ruta").value(hasItem("usuarios[0].planCompleto")));
	}

	@Test
	void superarElMaximoDeFilasEsError() throws Exception {
		StringBuilder bicis = new StringBuilder();
		for (int i = 0; i < 11; i++) {
			bicis.append(i == 0 ? "" : ",").append("{\"codigo\":\"B").append(i).append("\",\"estacionId\":1}");
		}

		validarComoSuper("{\"version\":1,\"bicicletas\":[" + bicis + "]}")
				.andExpect(jsonPath("$.valido").value(false))
				.andExpect(jsonPath("$.errores[0].mensaje").value(containsString("11 filas")));
	}

	@Test
	void laPlantillaSeDescargaComoAdjunto() throws Exception {
		mockMvc.perform(get("/api/migraciones/plantilla")
				.header("Authorization", "Bearer " + login("super@ejemplo.com", "SuperClaveSegura2026")))
				.andExpect(status().isOk())
				.andExpect(header().string("Content-Disposition", containsString("plantilla-migracion-v1.json")))
				.andExpect(jsonPath("$.version").value(1));
	}
}
