package com.mediconecta.seguridad.hash;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/** La config de funciones hash y el encoder que arma. Sin Spring: rapido. */
class FuncionesHashTest {

	private static final String HASH_BCRYPT = new BCryptPasswordEncoder().encode("clave-1234");

	private static FuncionesHash soloBcrypt() {
		return new FuncionesHash(List.of(new FuncionBcrypt()), List.of("bcrypt"), "bcrypt");
	}

	// --- config ---

	@Test
	void unaFuncionHabilitadaQueNoExisteFrenaElArranque() {
		assertThatThrownBy(() -> new FuncionesHash(List.of(new FuncionBcrypt()), List.of("bcrypt", "inventada"), "bcrypt"))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("inventada");
	}

	@Test
	void laDefaultTieneQueEstarHabilitada() {
		assertThatThrownBy(() -> new FuncionesHash(List.of(new FuncionBcrypt()), List.of(), "bcrypt"))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("app.seguridad.hash.default");
	}

	@Test
	void dosFuncionesConElMismoIdFrenanElArranque() {
		assertThatThrownBy(() -> new FuncionesHash(List.of(new FuncionBcrypt(), new FuncionBcrypt()),
				List.of("bcrypt"), "bcrypt"))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("mismo id");
	}

	// --- encoder ---

	@Test
	void lasClavesNuevasLlevanPrefijo() {
		PasswordEncoder encoder = soloBcrypt().passwordEncoder();

		String hash = encoder.encode("clave-nueva-1");

		assertThat(hash).startsWith("{bcrypt}$2");
		assertThat(encoder.matches("clave-nueva-1", hash)).isTrue();
		assertThat(encoder.upgradeEncoding(hash)).isFalse();
	}

	@Test
	void losHashesViejosSinPrefijoSiguenEntrandoYSeMarcanParaReHashear() {
		PasswordEncoder encoder = soloBcrypt().passwordEncoder();

		assertThat(encoder.matches("clave-1234", HASH_BCRYPT)).isTrue();
		assertThat(encoder.matches("otra", HASH_BCRYPT)).isFalse();
		assertThat(encoder.upgradeEncoding(HASH_BCRYPT)).isTrue();
	}

	@Test
	void unPrefijoDesconocidoNoValidaPeroNoExplota() {
		// Si explotara, el login daria 500 en vez de 401.
		assertThat(soloBcrypt().passwordEncoder().matches("clave", "{argon2}$argon2id$v=19$abc")).isFalse();
	}

	// --- importacion ---

	@Test
	void validaElAlgoritmoYElFormatoDelHashImportado() {
		FuncionesHash funciones = soloBcrypt();

		assertThat(funciones.validarImportado("bcrypt", HASH_BCRYPT)).isEmpty();
		assertThat(funciones.validarImportado("bcrypt", "$2a$10$corto")).get().asString()
				.contains("formato de bcrypt");
		assertThat(funciones.validarImportado("md5", "5f4dcc3b5aa765d61d8327deb882cf99")).get().asString()
				.contains("no soportado").contains("[bcrypt]");
	}

	@Test
	void seGuardaConPrefijoYSinReHashear() {
		assertThat(soloBcrypt().paraGuardar("bcrypt", HASH_BCRYPT)).isEqualTo("{bcrypt}" + HASH_BCRYPT);
	}

	@Test
	void bcryptAceptaLosHashesDePhp() {
		// $2y$ es lo que exporta PHP/Laravel.
		String deLaravel = "$2y" + HASH_BCRYPT.substring(3);
		FuncionesHash funciones = soloBcrypt();

		assertThat(funciones.validarImportado("bcrypt", deLaravel)).isEmpty();
		assertThat(funciones.passwordEncoder().matches("clave-1234", funciones.paraGuardar("bcrypt", deLaravel)))
				.isTrue();
	}
}
