package com.mediconecta.modulos.migracion.dto;

import java.util.List;


/**
 * Resultado de revisar un archivo: que modulos se detectaron, cuantas filas trae cada
 * uno, y todos los errores juntos (no solo el primero), para que la empresa corrija el
 * export de una sola vez.
 *
 * `valido` es false si hay al menos un error. Las advertencias no bloquean.
 * Si hay demasiados errores se devuelven los primeros y `erroresOmitidos` dice cuantos
 * quedaron afuera.
 */
public record ReporteMigracion(
		boolean valido,
		Integer version,
		String empresa,
		List<ModuloDetectado> modulos,
		List<ErrorMigracion> errores,
		int erroresOmitidos,
		List<ErrorMigracion> advertencias
) {

	public record ModuloDetectado(ModuloMigracion modulo, int filas) {
	}
}
