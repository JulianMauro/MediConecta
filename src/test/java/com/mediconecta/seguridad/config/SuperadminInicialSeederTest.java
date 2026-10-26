package com.mediconecta.seguridad.config;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.mediconecta.modulos.usuario.entity.Rol;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;

@ExtendWith(MockitoExtension.class)
class SuperadminInicialSeederTest {

	private static final String EMAIL = "super@ejemplo.com";
	private static final String PASSWORD_FUERTE = "SuperClaveSegura2026";

	@Mock
	private UsuarioRepository usuarioRepository;

	@Mock
	private PasswordEncoder passwordEncoder;

	private SuperadminInicialSeeder seeder(String email, String password) {
		return new SuperadminInicialSeeder(usuarioRepository, passwordEncoder, email, password);
	}

	@Test
	void sinEmailConfiguradoNoHaceNada() {
		seeder("", "").run();

		verifyNoInteractions(usuarioRepository);
	}

	@Test
	void creaElSuperadminConPasswordFuerte() {
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());
		when(passwordEncoder.encode(PASSWORD_FUERTE)).thenReturn("hash");

		seeder(" Super@Ejemplo.com ", PASSWORD_FUERTE).run();

		verify(usuarioRepository).save(argThat(u -> u.getRol() == Rol.SUPERADMIN && u.getEmail().equals(EMAIL)));
	}

	@Test
	void conPasswordDebilNoArranca() {
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> seeder(EMAIL, "corta123").run())
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("SUPERADMIN_PASSWORD");
		verify(usuarioRepository, never()).save(any());
	}

	@Test
	void noPromueveUnaCuentaExistente() {
		Usuario cliente = new Usuario("Juana", "Perez", EMAIL, "hash", null, null, Rol.CLIENTE);
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(cliente));

		seeder(EMAIL, PASSWORD_FUERTE).run();

		verify(usuarioRepository, never()).save(any());
	}
}
