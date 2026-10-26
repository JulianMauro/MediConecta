package com.mediconecta.modulos.migracion.dto;


/**
 * Secciones que puede traer un archivo de migracion. Todas son opcionales.
 * El orden es el de ejecucion: los planes antes que los usuarios que los referencian,
 * y las estaciones antes que las bicis que se anclan en ellas.
 */
public enum ModuloMigracion {

	PLANES,
	ESTACIONES,
	BICICLETAS,
	USUARIOS
}
