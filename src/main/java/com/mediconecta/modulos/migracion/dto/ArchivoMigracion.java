package com.mediconecta.modulos.migracion.dto;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;


/**
 * Raiz del archivo de migracion (formato v1, JSON).
 *
 * Las cuatro secciones son opcionales. Una seccion ausente o en null significa "este
 * modulo no se envio"; una lista vacia se acepta pero se avisa, porque suele ser un
 * export que salio mal.
 *
 * `List<@NotNull @Valid ...>`: un elemento null dentro de la lista (`[null]`) es un
 * error con su ruta, no un NullPointerException mas adelante.
 */
public record ArchivoMigracion(

		@NotNull(message = "falta la version del formato")
		Integer version,

		@Size(max = 150, message = "el nombre de la empresa no puede superar los 150 caracteres")
		String empresa,

		/** Con que funcion estan hasheadas las claves de los usuarios. Default: bcrypt. */
		@Pattern(regexp = FORMATO_ID_HASH, message = MENSAJE_ID_HASH)
		String algoritmoHash,

		List<@NotNull(message = "el plan no puede ser null") @Valid PlanMigracion> planes,

		List<@NotNull(message = "la estacion no puede ser null") @Valid EstacionMigracion> estaciones,

		List<@NotNull(message = "la bicicleta no puede ser null") @Valid BicicletaMigracion> bicicletas,

		List<@NotNull(message = "el usuario no puede ser null") @Valid UsuarioMigracion> usuarios
) {

	/** El id va entre llaves como prefijo del hash ({bcrypt}...): nada que pueda romperlo. */
	static final String FORMATO_ID_HASH = "^[a-z0-9-]{1,30}$";
	static final String MENSAJE_ID_HASH = "el algoritmoHash solo admite minusculas, numeros y guiones";

	public static final int VERSION_SOPORTADA = 1;
	public static final String ALGORITMO_HASH_DEFAULT = "bcrypt";

	/**
	 * Que modulos vinieron y cuantas filas trae cada uno, en orden de ejecucion.
	 * Una seccion en null no aparece; una vacia aparece con 0 filas.
	 */
	public Map<ModuloMigracion, Integer> modulosPresentes() {
		Map<ModuloMigracion, Integer> presentes = new EnumMap<>(ModuloMigracion.class);
		if (planes != null) {
			presentes.put(ModuloMigracion.PLANES, planes.size());
		}
		if (estaciones != null) {
			presentes.put(ModuloMigracion.ESTACIONES, estaciones.size());
		}
		if (bicicletas != null) {
			presentes.put(ModuloMigracion.BICICLETAS, bicicletas.size());
		}
		if (usuarios != null) {
			presentes.put(ModuloMigracion.USUARIOS, usuarios.size());
		}
		return presentes;
	}

	public int totalFilas() {
		return modulosPresentes().values().stream().mapToInt(Integer::intValue).sum();
	}

	public String algoritmoHashEfectivo() {
		return algoritmoHash != null ? algoritmoHash : ALGORITMO_HASH_DEFAULT;
	}
}
