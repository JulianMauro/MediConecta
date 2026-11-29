package com.mediconecta.modulos.reportes.dto;

/**
 * Algo que el admin deberia mirar. {@code ruta} es donde se resuelve (null si no hay una
 * pantalla para eso todavia).
 */
public record Alerta(String tipo, Gravedad gravedad, String titulo, String detalle, String ruta) {

	/** Declarada de mas grave a menos: el orden del enum es el orden de la lista. */
	public enum Gravedad {
		ALTA,
		MEDIA,
		BAJA
	}
}
