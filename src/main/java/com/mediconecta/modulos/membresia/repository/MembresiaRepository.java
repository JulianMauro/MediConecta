package com.mediconecta.modulos.membresia.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.mediconecta.modulos.membresia.entity.Membresia;


public interface MembresiaRepository extends JpaRepository<Membresia, Long> {

	/** Los usuarios migrados referencian su plan por nombre: puede haber mas de uno, y eso es ambiguo. */
	List<Membresia> findByNombreIgnoreCaseAndActivaTrue(String nombre);

	List<Membresia> findTop5ByNombreContainingIgnoreCase(String texto);

	/** Cuales de estos nombres (ya en minusculas) son de planes activos. Una query para todo el archivo. */
	@Query("select lower(m.nombre) from Membresia m where m.activa = true and lower(m.nombre) in :nombres")
	List<String> nombresActivosEntre(@Param("nombres") Collection<String> nombres);
}
