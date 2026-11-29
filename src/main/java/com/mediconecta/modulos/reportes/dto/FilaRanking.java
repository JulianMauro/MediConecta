package com.mediconecta.modulos.reportes.dto;

import java.math.BigDecimal;

/** Una fila de un ranking o de una tabla: etiqueta, valor y el id de la entidad si hay a donde enlazar. */
public record FilaRanking(Long id, String etiqueta, BigDecimal valor) {
}
