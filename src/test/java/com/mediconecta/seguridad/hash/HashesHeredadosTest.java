package com.mediconecta.seguridad.hash;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.mediconecta.modulos.migracion.dto.ErrorMigracion;
import com.mediconecta.modulos.migracion.dto.ReporteMigracion;
import com.mediconecta.modulos.migracion.service.MigracionService;
import com.mediconecta.modulos.usuario.entity.Rol;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;

/**
 * Usuarios cuya clave esta hasheada con una funcion que no es la default: entran con su
 * clave de siempre y en ese login se pasan a BCrypt.
 *
 * Usa una funcion de prueba (SHA-256 sin salt, solo para el test) registrada como bean,
 * igual que se sumaria la de una empresa real. Sin @Transactional: el re-hasheo se
 * escribe en su propia transaccion y hay que ver el resultado commiteado.
 */
@SpringBootTest(properties = "app.seguridad.hash.habilitados=bcrypt,prueba-sha256")
@AutoConfigureMockMvc
@ActiveProfiles("h2")
class HashesHeredadosTest {

	private static final String CLAVE = "clave-heredada-1";
	private static final String EMAIL_HEREDADO = "heredado.sha@ejemplo.com";
	private static final String EMAIL_VIEJO = "viejo.sin.prefijo@ejemplo.com";

	@TestConfiguration
	static class FuncionDePrueba {

		@Bean
		FuncionHash pruebaSha256() {
			return new FuncionHash() {
				private final Pattern formato = Pattern.compile("^[0-9a-f]{64}$");

				@Override
				public String id() {
					return "prueba-sha256";
				}

				@Override
				public boolean reconoce(String hash) {
					return formato.matcher(hash).matches();
				}

				@Override
				public PasswordEncoder encoder() {
					return new PasswordEncoder() {
						@Override
						public String encode(CharSequence clave) {
							throw new UnsupportedOperationException("funcion heredada: solo verifica");
						}

						@Override
						public boolean matches(CharSequence clave, String hash) {
							return sha256(clave.toString()).equals(hash);
						}
					};
				}
			};
		}
	}

	@Autowired private MockMvc mockMvc;
	@Autowired private UsuarioRepository usuarioRepository;
	@Autowired private MigracionService migracionService;

	@AfterEach
	void limpiar() {
		usuarioRepository.findByEmail(EMAIL_HEREDADO).ifPresent(usuarioRepository::delete);
		usuarioRepository.findByEmail(EMAIL_VIEJO).ifPresent(usuarioRepository::delete);
	}

	private ResultActions login(String email, String clave) throws Exception {
		return mockMvc.perform(post("/api/auth/login")
				.header("X-Forwarded-For", "203.0.113.100")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, clave)));
	}

	private static String sha256(String texto) {
		try {
			return HexFormat.of().formatHex(
					MessageDigest.getInstance("SHA-256").digest(texto.getBytes(StandardCharsets.UTF_8)));
		} catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}

	@Test
	void unUsuarioConOtraFuncionEntraYQuedaEnBcrypt() throws Exception {
		usuarioRepository.save(new Usuario("Heredado", "Sha", EMAIL_HEREDADO, "{prueba-sha256}" + sha256(CLAVE),
				null, null, Rol.CLIENTE));

		login(EMAIL_HEREDADO, "otra-clave").andExpect(status().isUnauthorized());
		login(EMAIL_HEREDADO, CLAVE).andExpect(status().isOk());

		String hash = usuarioRepository.findByEmail(EMAIL_HEREDADO).orElseThrow().getPasswordHash();
		assertThat(hash).startsWith("{bcrypt}$2");
		// Ya en BCrypt, sigue entrando con la misma clave.
		login(EMAIL_HEREDADO, CLAVE).andExpect(status().isOk());
	}

	@Test
	void unUsuarioDeAntesSinPrefijoEntraYQuedaConPrefijo() throws Exception {
		String viejo = new BCryptPasswordEncoder().encode(CLAVE);
		usuarioRepository.save(new Usuario("Viejo", "SinPrefijo", EMAIL_VIEJO, viejo, null, null, Rol.CLIENTE));

		login(EMAIL_VIEJO, CLAVE).andExpect(status().isOk());

		assertThat(usuarioRepository.findByEmail(EMAIL_VIEJO).orElseThrow().getPasswordHash()).startsWith("{bcrypt}$2");
	}

	@Test
	void laMigracionAceptaLaFuncionHabilitadaYValidaSuFormato() {
		ReporteMigracion reporte = migracionService.validar(new MockMultipartFile("archivo", "m.json",
				"application/json", """
						{"version":1,"algoritmoHash":"prueba-sha256","usuarios":[
						  {"nombre":"A","apellido":"B","email":"sha.ok@ejemplo.com","rol":"CLIENTE","passwordHash":"%s"},
						  {"nombre":"A","apellido":"B","email":"sha.mal@ejemplo.com","rol":"CLIENTE","passwordHash":"no-es-hex"}
						]}
						""".formatted(sha256(CLAVE)).getBytes(StandardCharsets.UTF_8)));

		assertThat(reporte.errores()).extracting(ErrorMigracion::ruta).containsExactly("usuarios[1].passwordHash");
		assertThat(reporte.errores().get(0).mensaje()).contains("formato de prueba-sha256");
	}
}
