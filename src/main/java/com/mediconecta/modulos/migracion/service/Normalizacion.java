package com.mediconecta.modulos.migracion.service;

import java.util.Locale;


/**
 * Como se comparan y se guardan los datos del archivo. Esta en un solo lugar para que la
 * validacion y la importacion usen exactamente la misma regla: si validar comparara
 * emails en minusculas e importar no, un duplicado pasaria la revision y romperia el
 * INSERT a mitad de la migracion.
 */
public final class Normalizacion {

	private Normalizacion() {
	}

	/** Para comparar referencias (codigos de estacion, nombres de plan): sin espacios ni mayusculas. */
	public static String clave(String valor) {
		return valor == null ? null : valor.trim().toLowerCase(Locale.ROOT);
	}

	/** Igual que UsuarioService: el email se guarda en minusculas. */
	public static String email(String valor) {
		return clave(valor);
	}

	/** Igual que UsuarioService.normalizar: los opcionales vacios quedan en null. */
	public static String opcional(String valor) {
		return valor == null || valor.isBlank() ? null : valor.trim();
	}

	public static boolean vacio(String valor) {
		return valor == null || valor.isBlank();
	}
}
