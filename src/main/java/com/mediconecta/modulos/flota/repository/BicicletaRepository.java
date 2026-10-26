package com.mediconecta.modulos.flota.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.mediconecta.modulos.flota.entity.Bicicleta;

public interface BicicletaRepository extends JpaRepository<Bicicleta, Long> {

	Optional<Bicicleta> findByCodigo(String codigo);

	boolean existsByCodigo(String codigo);

	/** Cuales de estos codigos ya estan tomados. Una query para todo un archivo de migracion. */
	@Query("select b.codigo from Bicicleta b where b.codigo in :codigos")
	List<String> codigosExistentesEntre(@Param("codigos") Collection<String> codigos);
}
