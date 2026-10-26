package com.mediconecta.modulos.migracion.service;

import com.mediconecta.modulos.migracion.dto.ReporteMigracion;


/**
 * Se pidio ejecutar un archivo con errores. El controller la responde con 422 y el
 * reporte completo, el mismo que daria /validar, para que la pantalla lo muestre igual.
 */
public class MigracionInvalidaException extends RuntimeException {

	private final transient ReporteMigracion reporte;

	public MigracionInvalidaException(ReporteMigracion reporte) {
		super("el archivo de migracion tiene errores");
		this.reporte = reporte;
	}

	public ReporteMigracion getReporte() {
		return reporte;
	}
}
