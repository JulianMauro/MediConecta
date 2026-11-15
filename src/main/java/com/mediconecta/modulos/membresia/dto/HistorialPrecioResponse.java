package com.mediconecta.modulos.membresia.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.mediconecta.modulos.membresia.entity.HistorialPrecioMembresia;

public record HistorialPrecioResponse(
		Long id,
		Instant fecha,
		BigDecimal precioAnterior,
		BigDecimal precioNuevo,
		BigDecimal tarifaAnterior,
		BigDecimal tarifaNueva,
		String adminEmail
) {

	public static HistorialPrecioResponse desde(HistorialPrecioMembresia h) {
		return new HistorialPrecioResponse(h.getId(), h.getFecha(), h.getPrecioAnterior(), h.getPrecioNuevo(),
				h.getTarifaAnterior(), h.getTarifaNueva(), h.getAdminEmail());
	}
}
