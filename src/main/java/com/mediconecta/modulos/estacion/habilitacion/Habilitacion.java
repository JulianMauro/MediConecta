package com.mediconecta.modulos.estacion.habilitacion;

import java.time.LocalDate;


/** Lo que devuelve el registro municipal para un lugar habilitado. */
public record Habilitacion(String expediente, LocalDate vence) {
}
