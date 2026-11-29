package com.mediconecta.modulos.reportes.dto;

import java.time.Instant;

/**
 * Proyeccion liviana de un viaje para los reportes: solo lo que se usa, sin traer el grafo de
 * entidades ni caer en N+1. El destino y el fin son null en un viaje en curso.
 */
public record ViajeFila(
		Long id,
		Instant fechaInicio,
		Instant fechaFin,
		boolean excedioTiempo,
		boolean excesoCondonado,
		Long origenId,
		String origenNombre,
		Long destinoId,
		String destinoNombre,
		Long membresiaId,
		String membresiaNombre,
		Long bicicletaId,
		Long usuarioId) {

	/** Duracion en minutos, o null si el viaje sigue en curso (no entra en promedios ni en destinos). */
	public Double duracionMinutos() {
		return fechaFin == null ? null : (fechaFin.toEpochMilli() - fechaInicio.toEpochMilli()) / 60000.0;
	}
}
