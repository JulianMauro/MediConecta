package com.mediconecta.modulos.mantenimiento.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.mediconecta.modulos.mantenimiento.entity.EstadoOrden;
import com.mediconecta.modulos.mantenimiento.entity.OrdenReparacion;
import com.mediconecta.modulos.mantenimiento.entity.TipoOrden;

public record OrdenReparacionResponse(
		Long id,
		Long bicicletaId,
		String bicicletaCodigo,
		TipoOrden tipo,
		EstadoOrden estado,
		String motivo,
		String abiertaPor,
		Instant fechaApertura,
		String cerradaPor,
		Instant fechaCierre,
		String resolucion,
		BigDecimal costo
) {

	public static OrdenReparacionResponse desde(OrdenReparacion o) {
		return new OrdenReparacionResponse(
				o.getId(),
				o.getBicicleta().getId(),
				o.getBicicleta().getCodigo(),
				o.getTipo(),
				o.getEstado(),
				o.getMotivo(),
				o.getAbiertaPor().getEmail(),
				o.getFechaApertura(),
				o.getCerradaPor() != null ? o.getCerradaPor().getEmail() : null,
				o.getFechaCierre(),
				o.getResolucion(),
				o.getCosto());
	}
}
