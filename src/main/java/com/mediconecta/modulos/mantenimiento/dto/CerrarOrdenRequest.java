package com.mediconecta.modulos.mantenimiento.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CerrarOrdenRequest(

		@NotBlank(message = "contá qué se hizo")
		@Size(max = 300, message = "la resolucion no puede superar los 300 caracteres")
		String resolucion,

		@DecimalMin(value = "0.0", message = "el costo no puede ser negativo")
		BigDecimal costo
) {
}
