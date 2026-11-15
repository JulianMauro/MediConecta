package com.mediconecta.modulos.mantenimiento.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.mediconecta.modulos.mantenimiento.entity.EstadoOrden;
import com.mediconecta.modulos.mantenimiento.entity.OrdenReparacion;

public interface OrdenReparacionRepository extends JpaRepository<OrdenReparacion, Long> {

	List<OrdenReparacion> findByBicicletaIdOrderByFechaAperturaDesc(Long bicicletaId);

	Optional<OrdenReparacion> findFirstByBicicletaIdAndEstado(Long bicicletaId, EstadoOrden estado);

	boolean existsByBicicletaIdAndEstado(Long bicicletaId, EstadoOrden estado);

	@Query("select o from OrdenReparacion o join fetch o.bicicleta where (:estado is null or o.estado = :estado) order by o.fechaApertura desc")
	List<OrdenReparacion> listar(@Param("estado") EstadoOrden estado);

	/** Cuando se cerro el ultimo service de cada bici: desde ahi se cuentan los viajes para el proximo. */
	@Query("select o.bicicleta.id, max(o.fechaCierre) from OrdenReparacion o where o.estado = com.mediconecta.modulos.mantenimiento.entity.EstadoOrden.CERRADA group by o.bicicleta.id")
	List<Object[]> ultimoCierrePorBicicleta();

	/** Viajes ya terminados de la bici despues de una fecha (Instant.EPOCH = todos). */
	@Query("select count(v) from Viaje v where v.bicicleta.id = :bicicletaId and v.fechaFin is not null and v.fechaFin > :desde")
	long contarViajesTerminados(@Param("bicicletaId") Long bicicletaId, @Param("desde") Instant desde);
}
