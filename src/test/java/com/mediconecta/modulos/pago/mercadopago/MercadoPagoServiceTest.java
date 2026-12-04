package com.mediconecta.modulos.pago.mercadopago;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.server.ResponseStatusException;

import com.mediconecta.modulos.membresia.entity.Membresia;
import com.mediconecta.modulos.pago.dto.CheckoutResponse;
import com.mediconecta.modulos.pago.entity.ConceptoPago;
import com.mediconecta.modulos.pago.entity.EstadoPago;
import com.mediconecta.modulos.pago.entity.Pago;
import com.mediconecta.modulos.pago.mercadopago.MercadoPagoCliente.PagoMercadoPago;
import com.mediconecta.modulos.pago.mercadopago.MercadoPagoCliente.Preferencia;
import com.mediconecta.modulos.pago.repository.PagoRepository;
import com.mediconecta.modulos.pago.service.PagoService;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.testutil.Datos;

@ExtendWith(MockitoExtension.class)
class MercadoPagoServiceTest {

	@Mock
	private MercadoPagoCliente cliente;
	@Mock
	private PagoService pagoService;
	@Mock
	private PagoRepository pagoRepository;

	private MercadoPagoService service;
	private Usuario usuario;
	private Pago pago;

	@BeforeEach
	void setUp() {
		service = new MercadoPagoService(cliente, pagoService, pagoRepository,
				"https://tunel.ejemplo/api/pagos/webhook/mercadopago", "http://localhost:5173");
		usuario = Datos.cliente(10L);
		Membresia plan = Datos.membresia();
		pago = Datos.conId(new Pago(usuario, null, plan, ConceptoPago.MEMBRESIA, new BigDecimal("1000.00")), 3L);
		pago.asegurarReferenciaExterna();
	}

	@Test
	@SuppressWarnings("unchecked")
	void elCheckoutLlevaMontoReferenciaYUrlsDeRetorno() {
		when(cliente.habilitado()).thenReturn(true);
		when(pagoService.buscarConPermiso(usuario, 3L)).thenReturn(pago);
		when(cliente.crearPreferencia(any())).thenReturn(new Preferencia("pref-1", "https://mp/checkout"));

		CheckoutResponse checkout = service.iniciarCheckout(usuario, 3L, "https://192.168.0.10");

		ArgumentCaptor<Map<String, Object>> body = ArgumentCaptor.forClass(Map.class);
		verify(cliente).crearPreferencia(body.capture());
		Map<String, Object> pref = body.getValue();
		Map<String, Object> item = ((List<Map<String, Object>>) pref.get("items")).get(0);
		assertThat(item.get("unit_price")).isEqualTo(new BigDecimal("1000.00"));
		assertThat(item.get("currency_id")).isEqualTo("ARS");
		assertThat(pref.get("external_reference")).isEqualTo(pago.getReferenciaExterna());
		assertThat(((Map<String, String>) pref.get("back_urls")).get("success"))
				.isEqualTo("https://192.168.0.10/pagos/resultado?pago=3");
		assertThat(pref.get("auto_return")).isEqualTo("approved");
		assertThat(pref.get("notification_url")).isEqualTo("https://tunel.ejemplo/api/pagos/webhook/mercadopago");
		assertThat(checkout.urlCheckout()).isEqualTo("https://mp/checkout");
		assertThat(pago.getPreferenciaId()).isEqualTo("pref-1");
	}

	@Test
	void siMercadoPagoNoRespondeElCheckoutDa503YElPagoSigueIntacto() {
		when(cliente.habilitado()).thenReturn(true);
		when(pagoService.buscarConPermiso(usuario, 3L)).thenReturn(pago);
		when(cliente.crearPreferencia(any())).thenThrow(new ResourceAccessException("Read timed out"));

		assertThatThrownBy(() -> service.iniciarCheckout(usuario, 3L, null))
				.isInstanceOfSatisfying(ResponseStatusException.class, e -> {
					assertThat(e.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
					assertThat(e.getReason()).isEqualTo(MercadoPagoService.MP_NO_RESPONDE);
				});
		assertThat(pago.getEstado()).isEqualTo(EstadoPago.PENDIENTE);
		assertThat(pago.getPreferenciaId()).isNull();
	}

	@Test
	void siMercadoPagoNoRespondeAlSincronizarSeDevuelveElEstadoConocido() {
		when(cliente.habilitado()).thenReturn(true);
		when(pagoService.buscarConPermiso(usuario, 3L)).thenReturn(pago);
		when(cliente.buscarPagos(pago.getReferenciaExterna())).thenThrow(new ResourceAccessException("Read timed out"));

		var respuesta = service.sincronizar(usuario, 3L);

		assertThat(respuesta.estadoMercadoPago()).isNull();
		verify(pagoService, never()).confirmarPorPasarela(anyLong(), any());
	}

	@Test
	void elTimeoutDelClienteEsDeCincoSegundos() {
		assertThat(MercadoPagoCliente.TIMEOUT).hasSeconds(5);
	}

	@Test
	void noSePagaUnPagoAjeno() {
		when(cliente.habilitado()).thenReturn(true);
		Usuario admin = Datos.admin(99L);
		when(pagoService.buscarConPermiso(admin, 3L)).thenReturn(pago);

		assertThatThrownBy(() -> service.iniciarCheckout(admin, 3L, null))
				.isInstanceOf(ResponseStatusException.class);
		verify(cliente, never()).crearPreferencia(any());
	}

	@Test
	void unPagoAprobadoPorElMontoCorrectoSeConfirma() {
		when(pagoRepository.findByReferenciaExterna(pago.getReferenciaExterna())).thenReturn(Optional.of(pago));

		service.aplicar(mp("approved", "1000"));

		verify(pagoService).confirmarPorPasarela(3L, "MP-55");
	}

	@Test
	void unPagoRechazadoNoConfirmaNada() {
		service.aplicar(mp("rejected", "1000"));

		verify(pagoService, never()).confirmarPorPasarela(anyLong(), any());
	}

	/** Si el monto cobrado no coincide no se salda: alguien podria haber armado otra preferencia. */
	@Test
	void unPagoAprobadoPorOtroMontoNoSeConfirma() {
		when(pagoRepository.findByReferenciaExterna(pago.getReferenciaExterna())).thenReturn(Optional.of(pago));

		service.aplicar(mp("approved", "1"));

		verify(pagoService, never()).confirmarPorPasarela(anyLong(), any());
	}

	@Test
	void unaReferenciaQueNoEsNuestraSeIgnora() {
		when(pagoRepository.findByReferenciaExterna("otra")).thenReturn(Optional.empty());

		service.aplicar(new PagoMercadoPago("MP-55", "approved", "accredited", "otra", new BigDecimal("1000"), "ARS"));

		verify(pagoService, never()).confirmarPorPasarela(anyLong(), any());
	}

	private PagoMercadoPago mp(String estado, String monto) {
		return new PagoMercadoPago("MP-55", estado, "x", pago.getReferenciaExterna(), new BigDecimal(monto), "ARS");
	}
}
