package com.mediconecta.modulos.membresia.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.mediconecta.modulos.membresia.entity.Membresia;
import com.mediconecta.modulos.membresia.entity.TipoMembresia;
import com.mediconecta.modulos.membresia.repository.MembresiaRepository;
import com.mediconecta.modulos.membresia.repository.SuscripcionUsuarioRepository;
import com.mediconecta.modulos.pago.dto.PagoResponse;
import com.mediconecta.modulos.pago.entity.ConceptoPago;
import com.mediconecta.modulos.pago.entity.Pago;
import com.mediconecta.modulos.pago.service.PagoService;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;
import com.mediconecta.testutil.Datos;

/** El bug: cada clic en "Contratar" generaba otro pago de plan, y pagandolos se compraban varios. */
@ExtendWith(MockitoExtension.class)
class SuscripcionUsuarioServiceTest {

	@Mock
	private SuscripcionUsuarioRepository suscripcionUsuarioRepository;
	@Mock
	private MembresiaRepository membresiaRepository;
	@Mock
	private UsuarioRepository usuarioRepository;
	@Mock
	private PagoService pagoService;
	@Mock
	private com.mediconecta.modulos.cupon.service.CuponService cuponService;

	private SuscripcionUsuarioService service;
	private Usuario cliente;
	private Membresia diario;
	private Membresia semanal;

	@BeforeEach
	void setUp() {
		service = new SuscripcionUsuarioService(suscripcionUsuarioRepository, membresiaRepository, usuarioRepository,
				pagoService, cuponService);
		cliente = Datos.cliente(10L);
		diario = Datos.membresia();
		semanal = Datos.conId(new Membresia("Semanal", TipoMembresia.SEMANAL, 45, new BigDecimal("5000"),
				new BigDecimal("10"), 10, 0), 2L);
		when(usuarioRepository.findByIdParaActualizar(10L)).thenReturn(Optional.of(cliente));
	}

	@Test
	void contratarSinNadaPendienteGeneraElPago() {
		Pago nuevo = Datos.conId(new Pago(cliente, null, diario, ConceptoPago.MEMBRESIA, diario.getPrecio()), 5L);
		when(membresiaRepository.findById(1L)).thenReturn(Optional.of(diario));
		when(pagoService.crear(cliente, null, diario, ConceptoPago.MEMBRESIA, diario.getPrecio())).thenReturn(nuevo);

		PagoResponse pago = service.contratar(10L, 1L);

		assertThat(pago.id()).isEqualTo(5L);
	}

	/** Doble clic o reintento: devuelve el mismo pago, no crea otro. */
	@Test
	void contratarDeNuevoElMismoPlanDevuelveElPagoPendiente() {
		Pago pendiente = Datos.conId(new Pago(cliente, null, diario, ConceptoPago.MEMBRESIA, diario.getPrecio()), 5L);
		when(membresiaRepository.findById(1L)).thenReturn(Optional.of(diario));
		when(pagoService.buscarMembresiaPendiente(10L)).thenReturn(Optional.of(pendiente));

		PagoResponse pago = service.contratar(10L, 1L);

		assertThat(pago.id()).isEqualTo(5L);
		verify(pagoService, never()).crear(any(), any(), any(), any(), any());
	}

	@Test
	void conUnPagoDePlanPendienteNoSePuedeContratarOtroPlan() {
		Pago pendiente = Datos.conId(new Pago(cliente, null, diario, ConceptoPago.MEMBRESIA, diario.getPrecio()), 5L);
		when(membresiaRepository.findById(2L)).thenReturn(Optional.of(semanal));
		when(pagoService.buscarMembresiaPendiente(10L)).thenReturn(Optional.of(pendiente));

		assertThatThrownBy(() -> service.contratar(10L, 2L))
				.isInstanceOf(ResponseStatusException.class)
				.hasMessageContaining("pago pendiente")
				.satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
		verify(pagoService, never()).crear(any(), any(), any(), any(), any());
	}
}
