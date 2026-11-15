package com.mediconecta.modulos.cupon.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.mediconecta.modulos.cupon.entity.Cupon;
import com.mediconecta.modulos.cupon.entity.TipoCupon;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public final class CuponDto {

	private CuponDto() {
	}

	public record CuponRequest(
			@NotBlank(message = "el codigo es obligatorio")
			@Size(max = 40, message = "el codigo no puede superar los 40 caracteres")
			@Pattern(regexp = "[A-Za-z0-9_-]+", message = "el codigo solo puede tener letras, numeros, guion y guion bajo")
			String codigo,

			@Size(max = 200, message = "la descripcion no puede superar los 200 caracteres")
			String descripcion,

			@NotNull(message = "el tipo es obligatorio")
			TipoCupon tipo,

			@NotNull(message = "el valor es obligatorio")
			@DecimalMin(value = "0.01", message = "el valor tiene que ser mayor a 0")
			BigDecimal valor,

			/** Null = vale para cualquier plan. */
			Long membresiaId,

			Instant vigenteDesde,
			Instant vigenteHasta,

			@Positive(message = "los usos maximos tienen que ser mayores a 0")
			Integer usosMaximos
	) {
	}

	public record CuponResponse(
			Long id,
			String codigo,
			String descripcion,
			TipoCupon tipo,
			BigDecimal valor,
			Long membresiaId,
			String membresiaNombre,
			Instant vigenteDesde,
			Instant vigenteHasta,
			Integer usosMaximos,
			long usos,
			boolean activo,
			/** Activo, dentro de sus fechas y con usos disponibles. */
			boolean utilizable
	) {

		public static CuponResponse desde(Cupon c, long usos, boolean utilizable) {
			return new CuponResponse(c.getId(), c.getCodigo(), c.getDescripcion(), c.getTipo(), c.getValor(),
					c.getMembresia() != null ? c.getMembresia().getId() : null,
					c.getMembresia() != null ? c.getMembresia().getNombre() : null, c.getVigenteDesde(),
					c.getVigenteHasta(), c.getUsosMaximos(), usos, c.isActivo(), utilizable);
		}
	}

	public record PrevisualizacionCupon(
			String codigo,
			String descripcion,
			BigDecimal precioOriginal,
			BigDecimal descuento,
			BigDecimal precioFinal
	) {
	}
}
