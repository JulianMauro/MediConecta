package com.mediconecta.modulos.reportes.dto;

import com.mediconecta.modulos.reportes.service.Agrupacion;
import com.mediconecta.modulos.reportes.service.RangoFechas;

public record RangoDto(String desde, String hasta, String zona, Agrupacion agrupar, boolean comparado) {

	public static RangoDto de(RangoFechas rango, boolean comparado) {
		return new RangoDto(rango.desde().toString(), rango.hasta().toString(), rango.zona().getId(),
				rango.agrupar(), comparado);
	}
}
