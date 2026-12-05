package com.mediconecta.modulos.pago.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.server.ResponseStatusException;

import com.mediconecta.modulos.auditoria.service.AuditoriaService;
import com.mediconecta.modulos.membresia.entity.EstadoSuscripcion;
import com.mediconecta.modulos.membresia.entity.SuscripcionUsuario;
import com.mediconecta.modulos.pago.dto.PagoAdminDto.ReintentoMasivoResponse;
import com.mediconecta.modulos.pago.dto.PagoResponse;
import com.mediconecta.modulos.pago.dto.SincronizacionPagoResponse;
import com.mediconecta.modulos.pago.entity.ConceptoPago;
import com.mediconecta.modulos.pago.entity.EstadoPago;
import com.mediconecta.modulos.pago.entity.Pago;
import com.mediconecta.modulos.pago.mercadopago.MercadoPagoCliente;
import com.mediconecta.modulos.pago.mercadopago.MercadoPagoService;
import com.mediconecta.modulos.pago.repository.PagoRepository;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;
import com.mediconecta.testutil.Datos;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PagoAdminServiceTest {

	private static final Long ADMIN = 99L;

	@Mock
	private PagoRepository pagos;
	@Mock
	private UsuarioRepository usuarios;
	@Mock
	private MercadoPagoCliente cliente;
	@Mock
	private MercadoPagoService mercadoPago;
	@Mock
	private AuditoriaService auditoria;

	private PagoAdminService service;
	private Usuario admin;

	@BeforeEach
	void preparar() {
		service = new PagoAdminService(pagos, usuarios, cliente, mercadoPago, auditoria);
		admin = Datos.admin(ADMIN);
		when(usuarios.findById(ADMIN)).thenReturn(Optional.of(admin));
	}

	// --- Reembolsos ---

	@Test
	void reembolsarUnPlanCobradoPorMercadoPagoDevuelveLaPlataYCancelaElPlan() {
		Pago pago = cobrado(1L, "123456");
		SuscripcionUsuario plan = Datos.conId(
				new SuscripcionUsuario(pago.getUsuario(), pago.getMembresia(), Instant.now(), Instant.now()), 5L);
		pago.asociarSuscripcion(plan);
		when(cliente.habilitado()).thenReturn(true);
		when(cliente.reembolsar("123456")).thenReturn("R-1");

		service.reembolsar(ADMIN, 1L, " se arrepintio ");

		assertThat(pago.getEstado()).isEqualTo(EstadoPago.REEMBOLSADO);
		assertThat(pago.getReferenciaReembolso()).isEqualTo("R-1");
		assertThat(pago.getMotivoReembolso()).isEqualTo("se arrepintio");
		assertThat(plan.getEstado()).isEqualTo(EstadoSuscripcion.CANCELADA);
		verify(auditoria).registrar(eq(ADMIN), eq("REEMBOLSAR_PAGO"), eq("PAGO"), eq(1L), contains("R-1"), any());
	}

	@Test
	void unPagoConfirmadoAManoSeReembolsaSinLlamarAMercadoPago() {
		Pago pago = cobrado(1L, "CUPON-X");
		when(cliente.habilitado()).thenReturn(true);

		service.reembolsar(ADMIN, 1L, "motivo");

		assertThat(pago.getEstado()).isEqualTo(EstadoPago.REEMBOLSADO);
		verify(cliente, never()).reembolsar(any());
	}

	@Test
	void siMercadoPagoNoAceptaElReembolsoElPagoSigueCobrado() {
		Pago pago = cobrado(1L, "123456");
		when(cliente.habilitado()).thenReturn(true);
		when(cliente.reembolsar("123456")).thenThrow(new ResourceAccessException("timeout"));

		assertThatThrownBy(() -> service.reembolsar(ADMIN, 1L, "motivo")).isInstanceOf(ResponseStatusException.class)
				.hasMessageContaining("502");
		assertThat(pago.getEstado()).isEqualTo(EstadoPago.PAGADO);
		verifyNoInteractions(auditoria);
	}

	@Test
	void soloSeReembolsaUnPagoCobrado() {
		Pago pago = pendiente(1L, true);

		assertThatThrownBy(() -> service.reembolsar(ADMIN, 1L, "motivo")).hasMessageContaining("409");
		assertThat(pago.getEstado()).isEqualTo(EstadoPago.PENDIENTE);
	}

	// --- Reintentos ---

	@Test
	void reintentarConsultaAMercadoPagoYDejaRegistro() {
		Pago pago = pendiente(1L, true);
		when(mercadoPago.habilitado()).thenReturn(true);
		when(mercadoPago.sincronizar(admin, 1L)).thenAnswer(inv -> {
			pago.confirmar("123456");
			return new SincronizacionPagoResponse(PagoResponse.desde(pago), "approved", "accredited");
		});

		var respuesta = service.reintentar(ADMIN, 1L);

		assertThat(respuesta.estado()).isEqualTo(EstadoPago.PAGADO);
		assertThat(respuesta.estadoPasarela()).isEqualTo("approved");
		verify(auditoria).registrar(eq(ADMIN), eq("REINTENTAR_PAGO"), eq("PAGO"), eq(1L), contains("approved"));
	}

	@Test
	void noSeReintentaSinPasarelaNiUnPagoResueltoNiUnoQueNuncaFueAlCheckout() {
		assertThatThrownBy(() -> service.reintentar(ADMIN, 1L)).hasMessageContaining("modo simulado");

		when(mercadoPago.habilitado()).thenReturn(true);
		cobrado(1L, "123456");
		assertThatThrownBy(() -> service.reintentar(ADMIN, 1L)).hasMessageContaining("solo se reintenta");

		pendiente(2L, false);
		assertThatThrownBy(() -> service.reintentar(ADMIN, 2L)).hasMessageContaining("nunca llegó al checkout");
		verify(mercadoPago, never()).sincronizar(any(), any());
	}

	@Test
	void reintentarTodosCuentaConfirmadosYFallidosYSigueSiUnoFalla() {
		Pago seCobro = pendiente(1L, true);
		Pago falla = pendiente(2L, true);
		Pago siguePendiente = pendiente(3L, true);
		Pago sinCheckout = pendiente(4L, false);
		Pago yaCobrado = cobrado(5L, "123456");
		when(pagos.findAll()).thenReturn(List.of(falla, seCobro, siguePendiente, sinCheckout, yaCobrado));
		when(mercadoPago.habilitado()).thenReturn(true);
		when(mercadoPago.sincronizar(admin, 1L)).thenAnswer(inv -> {
			seCobro.confirmar("999999");
			return new SincronizacionPagoResponse(PagoResponse.desde(seCobro), "approved", null);
		});
		when(mercadoPago.sincronizar(admin, 2L)).thenThrow(new ResourceAccessException("timeout"));
		when(mercadoPago.sincronizar(admin, 3L))
				.thenReturn(new SincronizacionPagoResponse(PagoResponse.desde(siguePendiente), "pending", null));

		assertThat(service.reintentarPendientes(ADMIN)).isEqualTo(new ReintentoMasivoResponse(3, 1, 1));
	}

	@Test
	void reintentarTodosSinPasarelaSeRechaza() {
		assertThatThrownBy(() -> service.reintentarPendientes(ADMIN)).hasMessageContaining("modo simulado");
	}

	private Pago pendiente(long id, boolean fueAlCheckout) {
		Pago pago = Datos.conId(new Pago(Datos.cliente(10L), null, Datos.membresia(), ConceptoPago.MEMBRESIA,
				new BigDecimal("1000")), id);
		if (fueAlCheckout) {
			pago.asegurarReferenciaExterna();
		}
		when(pagos.findById(id)).thenReturn(Optional.of(pago));
		when(pagos.findByIdParaActualizar(id)).thenReturn(Optional.of(pago));
		return pago;
	}

	private Pago cobrado(long id, String referencia) {
		Pago pago = pendiente(id, true);
		pago.confirmar(referencia);
		return pago;
	}
}
