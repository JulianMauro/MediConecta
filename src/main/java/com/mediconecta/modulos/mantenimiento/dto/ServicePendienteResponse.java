package com.mediconecta.modulos.mantenimiento.dto;

import java.time.Instant;

import com.mediconecta.modulos.flota.entity.EstadoBicicleta;

/** Una bici que ya hizo los viajes de un service preventivo desde el ultimo que se le hizo. */
public record ServicePendienteResponse(
		Long bicicletaId,
		String codigo,
		EstadoBicicleta estado,
		long viajesDesdeUltimoService,
		long umbral,
		Instant ultimoService
) {
}
