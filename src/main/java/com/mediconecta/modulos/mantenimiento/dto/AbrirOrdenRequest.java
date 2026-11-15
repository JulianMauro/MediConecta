package com.mediconecta.modulos.mantenimiento.dto;

import com.mediconecta.modulos.mantenimiento.entity.TipoOrden;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AbrirOrdenRequest(

		@NotNull(message = "la bicicleta es obligatoria")
		Long bicicletaId,

		/** A que almacen va la bici si hoy esta en un anclaje. Si ya esta en un almacen, se queda ahi. */
		Long almacenId,

		@NotNull(message = "el tipo es obligatorio")
		TipoOrden tipo,

		@NotBlank(message = "el motivo es obligatorio")
		@Size(max = 300, message = "el motivo no puede superar los 300 caracteres")
		String motivo
) {
}
