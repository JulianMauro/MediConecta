package com.mediconecta.modulos.estacion.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;

import com.mediconecta.modulos.estacion.entity.Anclaje;
import com.mediconecta.modulos.estacion.entity.EstadoDock;

public interface AnclajeRepository extends JpaRepository<Anclaje, Long> {

	List<Anclaje> findByEstacionIdAndEstado(Long estacionId, EstadoDock estado);

	boolean existsByEstacionIdAndNumero(Long estacionId, int numero);

	List<Anclaje> findByEstacionIdOrderByNumero(Long estacionId);

	long countByEstacionId(Long estacionId);

	/** Docks OCUPADO en los que no hay ninguna bici: quedaron trabados por un error. */
	@Query("""
			select a from Anclaje a join fetch a.estacion
			where a.estado = com.mediconecta.modulos.estacion.entity.EstadoDock.OCUPADO
			  and not exists (select b.id from Bicicleta b where b.anclaje = a)
			""")
	List<Anclaje> ocupadosSinBicicleta();

	@Query("select a from Anclaje a join fetch a.estacion")
	List<Anclaje> findAllConEstacion();

	/** Bloquea el anclaje de destino: dos viajes que cierran a la vez no pueden ocupar el mismo. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select a from Anclaje a where a.id = :id")
	Optional<Anclaje> findParaOcupar(Long id);
}
