package com.mediconecta.modulos.pago.mercadopago;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class FirmaWebhookMercadoPagoTest {

	private final FirmaWebhookMercadoPago firma = new FirmaWebhookMercadoPago("secreto-de-prueba");

	@Test
	void unaFirmaCalculadaConElSecretoEsValida() {
		String v1 = firma.hmacSha256Hex("id:123456;request-id:req-1;ts:1704908010;");

		assertThat(firma.esValida("ts=1704908010,v1=" + v1, "req-1", "123456")).isTrue();
	}

	@Test
	void siCambiaElIdLaFirmaYaNoSirve() {
		String v1 = firma.hmacSha256Hex("id:123456;request-id:req-1;ts:1704908010;");

		assertThat(firma.esValida("ts=1704908010,v1=" + v1, "req-1", "999999")).isFalse();
	}

	@Test
	void sinHeaderNoPasa() {
		assertThat(firma.esValida(null, "req-1", "123456")).isFalse();
		assertThat(firma.esValida("basura", "req-1", "123456")).isFalse();
	}

	@Test
	void sinSecretoConfiguradoNoSeValida() {
		assertThat(new FirmaWebhookMercadoPago("").esValida(null, null, "1")).isTrue();
	}
}
