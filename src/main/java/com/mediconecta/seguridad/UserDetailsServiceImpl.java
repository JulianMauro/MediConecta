package com.mediconecta.seguridad;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsPasswordService;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.mediconecta.modulos.usuario.repository.UsuarioRepository;


/** Le dice a Spring Security como buscar un usuario en nuestra base, y como actualizarle el hash. */
@Service
public class UserDetailsServiceImpl implements UserDetailsService, UserDetailsPasswordService {

	private static final Logger log = LoggerFactory.getLogger(UserDetailsServiceImpl.class);

	private final UsuarioRepository usuarioRepository;

	public UserDetailsServiceImpl(UsuarioRepository usuarioRepository) {
		this.usuarioRepository = usuarioRepository;
	}

	@Override
	@Transactional(readOnly = true)
	public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
		return usuarioRepository.findByEmail(email.trim().toLowerCase())
				.map(UserPrincipal::desde)
				.orElseThrow(() -> new UsernameNotFoundException("usuario no encontrado: " + email));
	}

	/**
	 * Re-hasheo despues de un login correcto: lo llama DaoAuthenticationProvider cuando el
	 * hash guardado no es de la funcion default (un usuario migrado con otro algoritmo, o
	 * uno creado antes de que los hashes llevaran prefijo). nuevoHash ya viene hecho con la
	 * default, a partir de la clave que el usuario acaba de tipear.
	 *
	 * REQUIRES_NEW porque el login corre en una transaccion readOnly (AuthService.login):
	 * adentro de esa, el cambio no se escribiria nunca.
	 */
	@Override
	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public UserDetails updatePassword(UserDetails user, String nuevoHash) {
		return usuarioRepository.findByEmail(user.getUsername())
				.map(usuario -> {
					usuario.reemplazarPasswordHash(nuevoHash);
					log.info("hash de clave actualizado a la funcion default para el usuario {}", usuario.getId());
					return (UserDetails) UserPrincipal.desde(usuario);
				})
				// Si no esta (todavia no se commiteo), el login sigue igual: se re-hashea en el proximo.
				.orElse(user);
	}
}
