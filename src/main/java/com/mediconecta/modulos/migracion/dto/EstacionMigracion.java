package com.mediconecta.modulos.migracion.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;


/**
 * Una estacion del archivo. Al importarse se crean tambien sus anclajes, numerados
 * 1..capacidad.
 *
 * `codigo` es una clave que vive solo dentro del archivo: sirve para que las bicis
 * digan en que estacion van. No se guarda en la base.
 */
public record EstacionMigracion(

		@NotBlank(message = "el codigo es obligatorio (lo usan las bicis para referenciar la estacion)")
		@Size(max = 50, message = "el codigo no puede superar los 50 caracteres")
		String codigo,

		@NotBlank(message = "el nombre es obligatorio")
		@Size(max = 100, message = "el nombre no puede superar los 100 caracteres")
		String nombre,

		@NotBlank(message = "la direccion es obligatoria")
		@Size(max = 255, message = "la direccion no puede superar los 255 caracteres")
		String direccion,

		@DecimalMin(value = "-90.0", message = "la latitud debe estar entre -90 y 90")
		@DecimalMax(value = "90.0", message = "la latitud debe estar entre -90 y 90")
		Double latitud,

		@DecimalMin(value = "-180.0", message = "la longitud debe estar entre -180 y 180")
		@DecimalMax(value = "180.0", message = "la longitud debe estar entre -180 y 180")
		Double longitud,

		/** Tope de cordura: cada unidad es una fila de anclaje. */
		@NotNull(message = "la capacidad es obligatoria")
		@Positive(message = "la capacidad debe ser mayor a 0")
		@Max(value = 200, message = "la capacidad no puede superar los 200 anclajes")
		Integer capacidad
) {

	/** Coordenadas a medias no ubican nada: o vienen las dos, o ninguna (y se geocodifica). */
	@AssertTrue(message = "latitud y longitud van juntas: indica las dos o ninguna")
	public boolean isCoordenadasCompletas() {
		return (latitud == null) == (longitud == null);
	}
}
