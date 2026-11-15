package com.mediconecta.modulos.flota.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record BicicletaRenombrarRequest(

		@NotBlank(message = "el codigo es obligatorio")
		@Size(max = 30, message = "el codigo no puede superar los 30 caracteres")
		String codigo
) {
}
