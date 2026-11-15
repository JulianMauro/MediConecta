package com.mediconecta.modulos.auditoria.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.mediconecta.modulos.auditoria.entity.RegistroAuditoria;

public interface RegistroAuditoriaRepository extends JpaRepository<RegistroAuditoria, Long> {

	/** Filtros opcionales: un null no filtra. q busca en detalle, motivo y email del admin. */
	@Query("""
			select r from RegistroAuditoria r
			where (:entidad is null or r.entidad = :entidad)
			  and (:accion is null or r.accion = :accion)
			  and (:entidadId is null or r.entidadId = :entidadId)
			  and (:q is null or lower(r.detalle) like lower(concat('%', cast(:q as string), '%'))
			       or lower(coalesce(r.motivo, '')) like lower(concat('%', cast(:q as string), '%'))
			       or lower(coalesce(r.adminEmail, '')) like lower(concat('%', cast(:q as string), '%')))
			order by r.fecha desc
			""")
	Page<RegistroAuditoria> buscar(@Param("entidad") String entidad, @Param("accion") String accion,
			@Param("entidadId") Long entidadId, @Param("q") String q, Pageable pageable);
}
