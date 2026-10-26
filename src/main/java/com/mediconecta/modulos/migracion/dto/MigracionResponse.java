package com.mediconecta.modulos.migracion.dto;

import java.time.Instant;

import com.mediconecta.modulos.migracion.entity.EstadoMigracion;
import com.mediconecta.modulos.migracion.entity.Migracion;


/** Una fila del historial de migraciones. */
public record MigracionResponse(
		Long id,
		Instant fecha,
		String superadmin,
		String nombreArchivo,
		String sha256,
		String empresa,
		EstadoMigracion estado,
		int planesCreados,
		int estacionesCreadas,
		int bicicletasCreadas,
		int usuariosCreados,
		String motivoFallo
) {

	public static MigracionResponse desde(Migracion m) {
		return new MigracionResponse(
				m.getId(),
				m.getFecha(),
				m.getSuperadmin().getEmail(),
				m.getNombreArchivo(),
				m.getSha256(),
				m.getEmpresa(),
				m.getEstado(),
				m.getPlanesCreados(),
				m.getEstacionesCreadas(),
				m.getBicicletasCreadas(),
				m.getUsuariosCreados(),
				m.getMotivoFallo());
	}
}
