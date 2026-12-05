package com.mediconecta.modulos.pago.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.mediconecta.modulos.auditoria.service.AuditoriaService;
import com.mediconecta.modulos.pago.entity.ResultadoWebhook;
import com.mediconecta.modulos.pago.entity.WebhookMercadoPago;
import com.mediconecta.modulos.pago.mercadopago.MercadoPagoService;
import com.mediconecta.modulos.pago.repository.WebhookMercadoPagoRepository;
import com.mediconecta.testutil.Datos;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WebhookLogServiceTest {

	@Mock
	private WebhookMercadoPagoRepository repository;
	@Mock
	private MercadoPagoService mercadoPago;
	@Mock
	private AuditoriaService auditoria;

	private WebhookLogService service;

	@BeforeEach
	void preparar() {
		service = new WebhookLogService(repository, mercadoPago, auditoria);
		when(mercadoPago.habilitado()).thenReturn(true);
	}

	@Test
	void recibirLoGuardaSinResolver() {
		when(repository.save(any())).thenAnswer(inv -> {
			WebhookMercadoPago w = inv.getArgument(0);
			assertThat(w.getResultado()).isEqualTo(ResultadoWebhook.RECIBIDO);
			return Datos.conId(w, 7L);
		});

		assertThat(service.recibir("payment", "123", "req")).isEqualTo(7L);
	}

	@Test
	void resolverGuardaElResultado() {
		WebhookMercadoPago webhook = webhook("123");

		service.resolver(1L, ResultadoWebhook.IGNORADO, "no era un pago");

		assertThat(webhook.getResultado()).isEqualTo(ResultadoWebhook.IGNORADO);
		assertThat(webhook.getDetalle()).isEqualTo("no era un pago");
	}

	@Test
	void reprocesarVuelveAConsultarElPagoYCuentaElReintento() {
		WebhookMercadoPago webhook = webhook("123");

		assertThat(service.reprocesar(99L, 1L).resultado()).isEqualTo(ResultadoWebhook.PROCESADO);

		verify(mercadoPago).procesarNotificacion("123");
		assertThat(webhook.getReintentos()).isEqualTo(1);
	}

	@Test
	void siElReprocesoFallaQuedaRegistradoElError() {
		WebhookMercadoPago webhook = webhook("123");
		doThrow(new IllegalStateException("MP caido")).when(mercadoPago).procesarNotificacion("123");

		assertThatThrownBy(() -> service.reprocesar(99L, 1L)).hasMessageContaining("502");

		assertThat(webhook.getResultado()).isEqualTo(ResultadoWebhook.ERROR);
		assertThat(webhook.getReintentos()).isEqualTo(1);
		verifyNoInteractions(auditoria);
	}

	/** Un aviso con firma falsa pudo mandarlo cualquiera: reprocesarlo seria saltearse el control. */
	@Test
	void unWebhookConFirmaInvalidaNoSeReprocesa() {
		webhook("123").resolver(ResultadoWebhook.FIRMA_INVALIDA, null);

		assertThatThrownBy(() -> service.reprocesar(99L, 1L)).hasMessageContaining("firma");
		verify(mercadoPago, never()).procesarNotificacion(any());
	}

	@Test
	void sinIdDePagoOSinPasarelaNoSeReprocesa() {
		webhook(" ");
		assertThatThrownBy(() -> service.reprocesar(99L, 1L)).hasMessageContaining("no trae un id");

		webhook("123");
		when(mercadoPago.habilitado()).thenReturn(false);
		assertThatThrownBy(() -> service.reprocesar(99L, 1L)).hasMessageContaining("503");
		verify(mercadoPago, never()).procesarNotificacion(any());
	}

	private WebhookMercadoPago webhook(String paymentId) {
		WebhookMercadoPago webhook = Datos.conId(new WebhookMercadoPago("payment", paymentId, "req"), 1L);
		when(repository.findById(1L)).thenReturn(Optional.of(webhook));
		return webhook;
	}
}
