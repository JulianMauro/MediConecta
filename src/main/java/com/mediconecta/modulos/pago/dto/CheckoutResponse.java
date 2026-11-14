package com.mediconecta.modulos.pago.dto;

/** urlCheckout: el init_point de Mercado Pago, a donde el front redirige al usuario. */
public record CheckoutResponse(Long pagoId, String preferenciaId, String urlCheckout) {
}
