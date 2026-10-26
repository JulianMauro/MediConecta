package com.mediconecta.modulos.migracion.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;


/**
 * Una bici del archivo. Se importa ya anclada en una estacion, sin pasar por el almacen:
 * la empresa la tenia operando en la calle.
 *
 * La estacion se indica con `estacion` (el codigo de una estacion de este mismo archivo)
 * o con `estacionId` (una estacion que ya existe en la base), nunca con los dos.
 * `anclaje` es opcional: sin el, va al primer anclaje libre.
 */
public record BicicletaMigracion(

		@NotBlank(message = "el codigo es obligatorio")
		@Size(max = 30, message = "el codigo no puede superar los 30 caracteres")
		String codigo,

		@Size(max = 50, message = "el codigo de estacion no puede superar los 50 caracteres")
		String estacion,

		@Positive(message = "el id de estacion debe ser mayor a 0")
		Long estacionId,

		@Positive(message = "el numero de anclaje debe ser mayor a 0")
		Integer anclaje
) {

	@AssertTrue(message = "indica 'estacion' (codigo del archivo) o 'estacionId' (estacion existente), exactamente uno")
	public boolean isReferenciaValida() {
		return (estacion == null) != (estacionId == null);
	}
}
