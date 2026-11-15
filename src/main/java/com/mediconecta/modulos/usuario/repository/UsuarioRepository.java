package com.mediconecta.modulos.usuario.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.mediconecta.modulos.usuario.entity.Usuario;

import jakarta.persistence.LockModeType;


public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

	/**
	 * Bloquea la fila del usuario hasta el fin de la transaccion. Serializa las
	 * operaciones de un mismo usuario que tienen que ver "lo que ya hay" antes de crear
	 * algo nuevo (ej. contratar un plan): dos requests simultaneos no pueden pasar los
	 * dos el chequeo y crear dos pagos.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select u from Usuario u where u.id = :id")
	Optional<Usuario> findByIdParaActualizar(@Param("id") Long id);

	/** Lo usa el login para buscar al usuario por su email. */
	Optional<Usuario> findByEmail(String email);

	/** Para el buscador global del panel: el texto en el email, el nombre, el apellido o el DNI. */
	List<Usuario> findTop8ByEmailContainingIgnoreCaseOrNombreContainingIgnoreCaseOrApellidoContainingIgnoreCaseOrDniContaining(
			String email, String nombre, String apellido, String dni);

	boolean existsByEmail(String email);

	boolean existsByDni(String dni);

	/** Cuales de estos emails ya estan registrados. Una query para todo un archivo de migracion. */
	@Query("select u.email from Usuario u where u.email in :emails")
	List<String> emailsExistentesEntre(@Param("emails") Collection<String> emails);

	/** Cuantos usuarios tienen un hash de una funcion dada (prefijo "{id}"). */
	long countByPasswordHashStartingWith(String prefijo);

	@Query("select u.dni from Usuario u where u.dni in :dnis")
	List<String> dnisExistentesEntre(@Param("dnis") Collection<String> dnis);
}
