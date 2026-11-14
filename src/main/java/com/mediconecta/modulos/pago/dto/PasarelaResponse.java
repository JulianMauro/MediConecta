package com.mediconecta.modulos.pago.dto;

/** Le dice al front como se paga: MERCADO_PAGO (checkout real) o SIMULADA (confirma directo). */
public record PasarelaResponse(String proveedor) {
}
