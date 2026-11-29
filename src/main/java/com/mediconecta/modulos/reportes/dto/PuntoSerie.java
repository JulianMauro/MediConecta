package com.mediconecta.modulos.reportes.dto;

import java.math.BigDecimal;

/** Un punto de una serie temporal: la etiqueta del balde (ver Agrupador) y su valor. */
public record PuntoSerie(String periodo, BigDecimal valor) {
}
