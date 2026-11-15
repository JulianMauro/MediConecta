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

	long countByAlmacenId(Long almacenId);

	List<Bicicleta> findTop8ByCodigoContainingIgnoreCase(String texto);

	/** Todas las bicis con su ubicacion cargada (anclaje+estacion o almacen): para los tableros de operacion. */
	@Query("select b from Bicicleta b left join fetch b.anclaje a left join fetch a.estacion left join fetch b.almacen")
	List<Bicicleta> findAllConUbicacion();

	/** Bicis marcadas EN_VIAJE a las que no les queda ningun viaje abierto. */
	@Query("""
			select b from Bicicleta b
			where b.estado = com.mediconecta.modulos.flota.entity.EstadoBicicleta.EN_VIAJE
			  and not exists (select v.id from Viaje v where v.bicicleta = b and v.fechaFin is null)
			""")
	List<Bicicleta> enViajeSinViajeAbierto();

	/** Bicis DISPONIBLES que no estan en ningun anclaje: no se pueden retirar de ningun lado. */
	@Query("""
			select b from Bicicleta b
			where b.estado = com.mediconecta.modulos.flota.entity.EstadoBicicleta.DISPONIBLE and b.anclaje is null
			""")
	List<Bicicleta> disponiblesSinAnclaje();

	/** Bicis ancladas en un dock que la base dice LIBRE o FUERA_SERVICIO. */
	@Query("""
			select b from Bicicleta b join fetch b.anclaje a join fetch a.estacion
			where a.estado <> com.mediconecta.modulos.estacion.entity.EstadoDock.OCUPADO
			""")
	List<Bicicleta> ancladasEnDockNoOcupado();

	/** Cuales de estos codigos ya estan tomados. Una query para todo un archivo de migracion. */
	@Query("select b.codigo from Bicicleta b where b.codigo in :codigos")
	List<String> codigosExistentesEntre(@Param("codigos") Collection<String> codigos);
}
