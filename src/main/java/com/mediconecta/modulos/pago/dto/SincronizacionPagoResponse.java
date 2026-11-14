package com.mediconecta.modulos.pago.dto;

/**
 * Resultado de volver del checkout: el Pago como quedo y el ultimo estado que reporta
 * Mercado Pago (approved, rejected, in_process...), para explicarle al usuario que paso.
 * estadoMercadoPago es null si todavia no hubo ningun intento de pago.
 */
public record SincronizacionPagoResponse(PagoResponse pago, String estadoMercadoPago, String detalleMercadoPago) {
}
