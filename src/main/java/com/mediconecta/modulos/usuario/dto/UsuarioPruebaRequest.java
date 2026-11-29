package com.mediconecta.modulos.usuario.dto;

import jakarta.validation.constraints.NotNull;

public record UsuarioPruebaRequest(@NotNull Boolean esPrueba) {
}
