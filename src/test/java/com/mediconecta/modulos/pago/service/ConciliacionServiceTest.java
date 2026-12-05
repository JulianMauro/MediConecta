package com.mediconecta.modulos.pago.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.mediconecta.modulos.membresia.entity.SuscripcionUsuario;
import com.mediconecta.modulos.membresia.repository.SuscripcionUsuarioRepository;
import com.mediconecta.modulos.pago.dto.PagoAdminDto.ConciliacionResponse;
import com.mediconecta.modulos.pago.dto.PagoAdminDto.FilaConciliacion;
import com.mediconecta.modulos.pago.entity.ConceptoPago;
import com.mediconecta.modulos.pago.entity.Pago;
import com.mediconecta.modulos.pago.mercadopago.MercadoPagoCliente;
import com.mediconecta.modulos.pago.mercadopago.MercadoPagoCliente.PagoMercadoPago;
import com.mediconecta.modulos.pago.repository.PagoRepository;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.testutil.Datos;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ConciliacionServiceTest {

	private static final BigDecimal MIL = new BigDecimal("1000");

	@Mock
	private PagoRepository pagos;
	@Mock
	private SuscripcionUsuarioRepository suscripciones;
	@Mock
	private MercadoPagoCliente cliente;

	private final Usuario usuario = Datos.cliente(10L);
	private ConciliacionService service;

	@BeforeEach
	void preparar() {
		service = new ConciliacionService(pagos, suscripciones, cliente, 2);
		when(cliente.habilitado()).thenReturn(true);
	}

	@ParameterizedTest
	@CsvSource({
			"approved, 1000, OK",
			"approved, 900,  DIFERENCIA_MONTO",
			"approved, ,     DIFERENCIA_MONTO",
			"refunded, 1000, ESTADO_DISTINTO" })
	void comparaUnPagoCobradoConLoQueDiceMercadoPago(String estado, BigDecimal monto, String resultado) {
		cargar(cobrado(1L, "123456"));
		when(cliente.obtenerPago("123456")).thenReturn(Optional.of(enMercadoPago(estado, monto)));

		ConciliacionResponse respuesta = conciliar();

		assertThat(respuesta.revisados()).isEqualTo(1);
		assertThat(respuesta.totalRegistrado()).isEqualByComparingTo(MIL);
		if (resultado.equals("OK")) {
			assertThat(respuesta.filas()).isEmpty();
			assertThat(respuesta.conDiferencias()).isZero();
			assertThat(respuesta.totalPasarela()).isEqualByComparingTo(MIL);
		} else {
			assertThat(respuesta.filas()).extracting(FilaConciliacion::resultado).containsExactly(resultado);
			assertThat(respuesta.conDiferencias()).isEqualTo(1);
		}
	}

	@Test
	void unPagoReembolsadoTieneQueFigurarDevueltoEnMercadoPago() {
		Pago pago = cobrado(1L, "123456");
		pago.reembolsar("motivo", "R-1");
		cargar(pago);
		when(cliente.obtenerPago("123456")).thenReturn(Optional.of(enMercadoPago("refunded", MIL)));

		ConciliacionResponse respuesta = conciliar();

		assertThat(respuesta.filas()).isEmpty();
		assertThat(respuesta.totalRegistrado()).isZero();
	}

	@Test
	void avisaSiMercadoPagoNoConoceElPago() {
		cargar(cobrado(1L, "123456"));
		when(cliente.obtenerPago("123456")).thenReturn(Optional.empty());

		assertThat(resultados()).containsExactly("NO_ENCONTRADO_EN_MP");
	}

	@Test
	void avisaSiMercadoPagoCobroUnPagoQueAcaSiguePendiente() {
		Pago pago = pendiente(1L);
		pago.asegurarReferenciaExterna();
		cargar(pago);
		when(cliente.buscarPagos(pago.getReferenciaExterna()))
				.thenReturn(List.of(enMercadoPago("rejected", MIL), enMercadoPago("approved", MIL)));

		assertThat(resultados()).containsExactly("COBRADO_SIN_REGISTRAR");
	}

	@Test
	void unPagoConfirmadoAManoSeMuestraPeroNoEsUnaDiferencia() {
		cargar(cobrado(1L, "CUPON-X"));

		ConciliacionResponse respuesta = conciliar();

		assertThat(respuesta.filas()).extracting(FilaConciliacion::resultado).containsExactly("SIN_PASARELA");
		assertThat(respuesta.conDiferencias()).isZero();
		verify(cliente, never()).obtenerPago(any());
	}

	@Test
	void pasadoElTopeDeConsultasInformaCuantosQuedaronSinRevisar() {
		cargar(cobrado(1L, "111111"), cobrado(2L, "222222"), cobrado(3L, "333333"), cobrado(4L, "CUPON-X"));
		when(cliente.obtenerPago(any())).thenReturn(Optional.of(enMercadoPago("approved", MIL)));

		ConciliacionResponse respuesta = conciliar();

		assertThat(respuesta.sinRevisar()).isEqualTo(1);
		assertThat(respuesta.revisados()).isEqualTo(3);
	}

	@Test
	void ignoraLoQueEstaFueraDelRangoYLosPendientesQueNuncaFueronAlCheckout() {
		cargar(cobrado(1L, "123456"), pendiente(2L));

		assertThat(conciliar().revisados()).isEqualTo(1);
		assertThat(service.conciliar(Instant.now().plus(Duration.ofDays(1)), Instant.now().plus(Duration.ofDays(2))).revisados())
				.isZero();
	}

	// --- Modo simulado: solo coherencia interna ---

	@Test
	void sinPasarelaAvisaDeUnPagoSinReferenciaYDeUnPlanCobradoQueNoSeActivo() {
		when(cliente.habilitado()).thenReturn(false);
		cargar(cobrado(1L, " "), cobrado(2L, "REF"));

		ConciliacionResponse respuesta = conciliar();

		assertThat(respuesta.modo()).isEqualTo("SIMULADA");
		assertThat(respuesta.totalPasarela()).isNull();
		assertThat(respuesta.filas()).extracting(FilaConciliacion::resultado)
				.containsExactlyInAnyOrder("PAGADO_SIN_REFERENCIA", "SIN_SUSCRIPCION");
	}

	@Test
	void sinPasarelaUnPagoViejoVaBienSiElUsuarioTuvoEsePlan() {
		when(cliente.habilitado()).thenReturn(false);
		cargar(cobrado(1L, "REF"));
		when(suscripciones.findByUsuarioId(10L)).thenReturn(
				List.of(new SuscripcionUsuario(usuario, Datos.membresia(), Instant.now(), Instant.now())));

		assertThat(resultados()).isEmpty();
	}

	private Pago pendiente(long id) {
		return Datos.conId(new Pago(usuario, null, Datos.membresia(), ConceptoPago.MEMBRESIA, MIL), id);
	}

	private Pago cobrado(long id, String referencia) {
		Pago pago = pendiente(id);
		pago.confirmar(referencia);
		return pago;
	}

	private static PagoMercadoPago enMercadoPago(String estado, BigDecimal monto) {
		return new PagoMercadoPago("123456", estado, null, null, monto, "ARS");
	}

	private void cargar(Pago... lista) {
		when(pagos.findAll()).thenReturn(List.of(lista));
	}

	private List<String> resultados() {
		return conciliar().filas().stream().map(FilaConciliacion::resultado).toList();
	}

	private ConciliacionResponse conciliar() {
		return service.conciliar(Instant.now().minus(Duration.ofDays(1)), Instant.now().plus(Duration.ofDays(1)));
	}
}
