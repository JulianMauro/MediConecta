package com.mediconecta.modulos.auditoria.dto;

import java.time.Instant;

import com.mediconecta.modulos.auditoria.entity.RegistroAuditoria;

public record RegistroAuditoriaResponse(
		Long id,
		Instant fecha,
		String adminEmail,
		String accion,
		String entidad,
		Long entidadId,
		String detalle,
		String motivo
) {

	public static RegistroAuditoriaResponse desde(RegistroAuditoria r) {
		return new RegistroAuditoriaResponse(r.getId(), r.getFecha(), r.getAdminEmail(), r.getAccion(),
				r.getEntidad(), r.getEntidadId(), r.getDetalle(), r.getMotivo());
	}
}
