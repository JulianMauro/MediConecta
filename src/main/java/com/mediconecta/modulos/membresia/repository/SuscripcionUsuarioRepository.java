package com.mediconecta.modulos.membresia.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.mediconecta.modulos.membresia.entity.EstadoSuscripcion;
import com.mediconecta.modulos.membresia.entity.SuscripcionUsuario;

public interface SuscripcionUsuarioRepository extends JpaRepository<SuscripcionUsuario, Long>, org.springframework.data.jpa.repository.JpaSpecificationExecutor<SuscripcionUsuario> {

	/**
	 * El plan "vigente ahora": ACTIVA y todavia no vencio segun su fecha. No alcanza con
	 * mirar el estado solo, porque nada pasa una suscripcion a VENCIDA automaticamente
	 * al llegar la fecha (no hay job para eso en este POC).
	 */
	Optional<SuscripcionUsuario> findByUsuarioIdAndEstadoAndFechaFinAfter(Long usuarioId, EstadoSuscripcion estado,
			Instant ahora);

	List<SuscripcionUsuario> findByUsuarioId(Long usuarioId);

	/** Suscripciones que siguen ACTIVA pero cuya fecha de fin ya paso: hay que pasarlas a VENCIDA. */
	@Query("select s from SuscripcionUsuario s join fetch s.usuario join fetch s.membresia "
			+ "where s.estado = com.mediconecta.modulos.membresia.entity.EstadoSuscripcion.ACTIVA and s.fechaFin <= :ahora")
	List<SuscripcionUsuario> vencidasAl(@Param("ahora") Instant ahora);

	/** Planes ya en curso que vencen antes del limite y a cuyo usuario todavia no se le aviso. */
	@Query("select s from SuscripcionUsuario s join fetch s.usuario join fetch s.membresia "
			+ "where s.estado = com.mediconecta.modulos.membresia.entity.EstadoSuscripcion.ACTIVA "
			+ "and s.fechaInicio <= :ahora and s.fechaFin > :ahora and s.fechaFin <= :limite "
			+ "and s.avisoVencimientoEnviado = false")
	List<SuscripcionUsuario> porVencerSinAviso(@Param("ahora") Instant ahora, @Param("limite") Instant limite);
}
