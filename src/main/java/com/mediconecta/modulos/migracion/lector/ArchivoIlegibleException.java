package com.mediconecta.modulos.migracion.lector;


/**
 * El archivo no se pudo convertir en un ArchivoMigracion: no es JSON, tiene un campo
 * desconocido, un tipo equivocado, etc. Trae la ruta al dato para que el reporte la
 * muestre igual que un error de validacion.
 */
public class ArchivoIlegibleException extends RuntimeException {

	private final String ruta;

	public ArchivoIlegibleException(String ruta, String mensaje) {
		super(mensaje);
		this.ruta = ruta;
	}

	public String getRuta() {
		return ruta;
	}
}
