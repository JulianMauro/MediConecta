package com.mediconecta.modulos.migracion.repository;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.mediconecta.modulos.migracion.entity.EstadoMigracion;
import com.mediconecta.modulos.migracion.entity.Migracion;


public interface MigracionRepository extends JpaRepository<Migracion, Long> {

	/** Un archivo que ya se migro bien no se ejecuta de nuevo (duplicaria flota y usuarios). */
	boolean existsBySha256AndEstado(String sha256, EstadoMigracion estado);

	/** Historial, la mas reciente primero. Trae el superadmin en la misma query (lo muestra la tabla). */
	@EntityGraph(attributePaths = "superadmin")
	List<Migracion> findAllByOrderByFechaDescIdDesc();
}
