package com.mediconecta.modulos.migracion.lector;

import com.mediconecta.modulos.migracion.dto.ArchivoMigracion;


/**
 * Convierte el archivo subido en un ArchivoMigracion. Hoy hay una sola implementacion
 * (JSON); la interfaz existe para sumar despues un ZIP con un CSV por seccion, que es
 * lo que una empresa exporta de una planilla, sin tocar la validacion ni la escritura.
 */
public interface LectorArchivoMigracion {

	/** @throws ArchivoIlegibleException si el contenido no respeta el formato */
	ArchivoMigracion leer(byte[] contenido);
}
