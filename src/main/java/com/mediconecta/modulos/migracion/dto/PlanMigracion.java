package com.mediconecta.modulos.migracion.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import com.mediconecta.modulos.membresia.entity.TipoMembresia;


/**
 * Un plan del archivo. Mismas reglas que MembresiaRequest, pero con wrappers en vez de
 * int: un campo que falta tiene que ser "obligatorio", no un 0 que pasa la validacion.
 */
public record PlanMigracion(

		@NotBlank(message = "el nombre es obligatorio")
		@Size(max = 100, message = "el nombre no puede superar los 100 caracteres")
		String nombre,

		@NotNull(message = "el tipo es obligatorio")
		TipoMembresia tipo,

		@NotNull(message = "el tiempo permitido es obligatorio")
		@Positive(message = "el tiempo permitido debe ser mayor a 0")
		Integer tiempoPermitidoMinutos,

		@NotNull(message = "el precio es obligatorio")
		@DecimalMin(value = "0.0", message = "el precio no puede ser negativo")
		BigDecimal precio,

		@NotNull(message = "la tarifa por minuto extra es obligatoria")
		@DecimalMin(value = "0.0", message = "la tarifa por minuto extra no puede ser negativa")
		BigDecimal tarifaMinutoExtra,

		@NotNull(message = "los viajes por dia son obligatorios")
		@Positive(message = "los viajes por dia deben ser mayor a 0")
		Integer viajesPorDia,

		@NotNull(message = "el tiempo de espera es obligatorio")
		@PositiveOrZero(message = "el tiempo de espera no puede ser negativo")
		Integer tiempoEsperaMinutos
) {
}
