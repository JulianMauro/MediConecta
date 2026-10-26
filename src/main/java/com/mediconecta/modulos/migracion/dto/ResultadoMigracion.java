package com.mediconecta.modulos.migracion.dto;

import java.util.List;


/**
 * Respuesta de una ejecucion exitosa: el registro de auditoria (con lo que se creo) y las
 * advertencias, que incluyen las estaciones que no se pudieron geocodificar.
 */
public record ResultadoMigracion(MigracionResponse migracion, List<ErrorMigracion> advertencias) {
}
