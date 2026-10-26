package com.mediconecta.seguridad.hash;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import com.mediconecta.modulos.usuario.repository.UsuarioRepository;


/**
 * Avisa al arrancar si se saco de app.seguridad.hash.habilitados una funcion que todavia
 * tiene usuarios: esos no pueden entrar (su clave no valida contra nada).
 *
 * Es un aviso y no un error a proposito: deshabilitar una funcion vieja puede ser una
 * decision consciente (por ejemplo, despues de pedirles que reseteen la clave).
 */
@Component
class VerificacionFuncionesHash implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(VerificacionFuncionesHash.class);

	private final FuncionesHash funcionesHash;
	private final UsuarioRepository usuarioRepository;

	VerificacionFuncionesHash(FuncionesHash funcionesHash, UsuarioRepository usuarioRepository) {
		this.funcionesHash = funcionesHash;
		this.usuarioRepository = usuarioRepository;
	}

	@Override
	public void run(ApplicationArguments args) {
		for (String id : funcionesHash.implementadasNoHabilitadas()) {
			long usuarios = usuarioRepository.countByPasswordHashStartingWith("{" + id + "}");
			if (usuarios > 0) {
				log.warn("{} usuario(s) tienen la clave hasheada con '{}', que no esta en app.seguridad.hash.habilitados: "
						+ "no van a poder iniciar sesion", usuarios, id);
			}
		}
	}
}
