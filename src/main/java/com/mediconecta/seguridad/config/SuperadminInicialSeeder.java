package com.mediconecta.seguridad.config;

import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.mediconecta.modulos.usuario.entity.Rol;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;


/**
 * Crea el SUPERADMIN al arrancar, si SUPERADMIN_EMAIL esta configurado.
 *
 * Es el UNICO camino para que exista un SUPERADMIN: ni el panel, ni el registro, ni
 * la migracion pueden asignar ese rol (ver UsuarioService). Asi, darlo depende de
 * quien controla las variables de entorno del servidor, no de quien tiene un ADMIN.
 *
 * A diferencia de AdminInicialSeeder, es opcional y sin defaults: si no se configura,
 * no hay superadmin y el Migration Manager queda inaccesible, que es lo seguro.
 */
@Component
public class SuperadminInicialSeeder implements CommandLineRunner {

	private static final Logger log = LoggerFactory.getLogger(SuperadminInicialSeeder.class);
	private static final int PASSWORD_MIN_LARGO = 16;

	private final UsuarioRepository usuarioRepository;
	private final PasswordEncoder passwordEncoder;
	private final String email;
	private final String password;

	public SuperadminInicialSeeder(UsuarioRepository usuarioRepository, PasswordEncoder passwordEncoder,
			@Value("${app.superadmin-inicial.email:}") String email,
			@Value("${app.superadmin-inicial.password:}") String password) {
		this.usuarioRepository = usuarioRepository;
		this.passwordEncoder = passwordEncoder;
		this.email = email.trim().toLowerCase();
		this.password = password;
	}

	@Override
	public void run(String... args) {
		if (email.isBlank()) {
			return;
		}

		Optional<Usuario> existente = usuarioRepository.findByEmail(email);
		if (existente.isPresent()) {
			// No se promueve una cuenta existente: si ese email es de un CLIENTE o un ADMIN,
			// convertirlo en superadmin en silencio le daria el rol a quien ya conoce esa clave.
			if (existente.get().getRol() != Rol.SUPERADMIN) {
				log.warn("SUPERADMIN_EMAIL ya pertenece a un usuario con rol {}: no se creo el superadmin. "
						+ "Usá un email que no este registrado.", existente.get().getRol());
			}
			return;
		}

		// Falla el arranque en vez de crear una cuenta debil: es la cuenta de mas privilegio
		// del sistema, y una vez creada cambiar la variable de entorno ya no la modifica.
		if (!esPasswordFuerte(password)) {
			throw new IllegalStateException("SUPERADMIN_PASSWORD debe tener al menos " + PASSWORD_MIN_LARGO
					+ " caracteres, con letras y numeros. Generá una: openssl rand -base64 24");
		}

		usuarioRepository.save(new Usuario(
				"Super",
				"Admin",
				email,
				passwordEncoder.encode(password),
				null,
				null,
				Rol.SUPERADMIN));

		log.info("usuario SUPERADMIN inicial creado");
	}

	private static boolean esPasswordFuerte(String password) {
		return password.length() >= PASSWORD_MIN_LARGO
				&& password.chars().anyMatch(Character::isLetter)
				&& password.chars().anyMatch(Character::isDigit);
	}
}
