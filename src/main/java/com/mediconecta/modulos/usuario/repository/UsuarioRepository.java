package com.mediconecta.modulos.usuario.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.mediconecta.modulos.usuario.entity.Usuario;


public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

	/** Lo usa el login para buscar al usuario por su email. */
	Optional<Usuario> findByEmail(String email);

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
