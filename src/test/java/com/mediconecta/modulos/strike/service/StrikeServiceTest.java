package com.mediconecta.modulos.strike.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.mediconecta.modulos.notificacion.entity.TipoNotificacion;
import com.mediconecta.modulos.notificacion.service.NotificacionService;
import com.mediconecta.modulos.pago.entity.ConceptoPago;
import com.mediconecta.modulos.pago.entity.Pago;
import com.mediconecta.modulos.pago.service.PagoService;
import com.mediconecta.modulos.strike.entity.EstadoStrike;
import com.mediconecta.modulos.strike.entity.Strike;
import com.mediconecta.modulos.strike.repository.StrikeRepository;
import com.mediconecta.modulos.usuario.entity.BloqueoCuenta;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.modulos.usuario.repository.BloqueoCuentaRepository;
import com.mediconecta.modulos.viaje.entity.Viaje;
import com.mediconecta.testutil.Datos;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StrikeServiceTest {

	@Mock
	private StrikeRepository strikes;
	@Mock
	private PagoService pagoService;
	@Mock
	private BloqueoCuentaRepository bloqueos;
	@Mock
	private NotificacionService notificaciones;

	private final Usuario cliente = Datos.cliente(10L);
	/** 45 minutos con un plan de 30 a 10 pesos el minuto extra. */
	private final Viaje viaje = Datos.viajeEnCurso(1L, cliente, 45);
	private StrikeService service;

	@BeforeEach
	void preparar() {
		service = new StrikeService(strikes, pagoService, bloqueos, notificaciones);
		when(strikes.save(any())).thenAnswer(inv -> inv.getArgument(0));
	}

	@Test
	void pasarseDelTiempoCobraSoloLosMinutosExtraYAvisa() {
		Pago pago = new Pago(cliente, viaje, null, ConceptoPago.TIEMPO_EXTRA, new BigDecimal("150"));
		when(pagoService.crear(cliente, viaje, null, ConceptoPago.TIEMPO_EXTRA, new BigDecimal("150"))).thenReturn(pago);

		Strike strike = service.generarPorExceso(cliente, viaje);

		assertThat(strike.getEstado()).isEqualTo(EstadoStrike.ACTIVO);
		assertThat(strike.getPago()).isSameAs(pago);
		verify(notificaciones).crear(eq(cliente), eq(viaje), eq(TipoNotificacion.TIEMPO_EXTRA), any());
	}

	@Test
	void sinExcesoElMontoEsCero() {
		assertThat(StrikeService.montoPorExceso(Datos.viajeEnCurso(2L, cliente, 20))).isZero();
	}

	@Test
	void conDosStrikesActivosNoSeBloquea() {
		activos(2);

		service.generarPorExceso(cliente, viaje);

		verify(bloqueos, never()).save(any());
	}

	@Test
	void alTercerStrikeActivoSeBloqueaLaCuentaYSeAvisa() {
		activos(3);

		service.generarPorExceso(cliente, viaje);

		verify(bloqueos).save(any(BloqueoCuenta.class));
		verify(notificaciones).crear(eq(cliente), eq(null), eq(TipoNotificacion.BLOQUEO), any());
	}

	@Test
	void unaCuentaYaBloqueadaNoSeBloqueaDosVeces() {
		activos(4);
		when(bloqueos.findByUsuarioIdAndActivoTrue(10L)).thenReturn(Optional.of(new BloqueoCuenta(cliente, "3 strikes")));

		service.generarPorExceso(cliente, viaje);

		verify(bloqueos, never()).save(any());
	}

	private void activos(int cantidad) {
		when(strikes.findByUsuarioIdAndEstado(10L, EstadoStrike.ACTIVO))
				.thenReturn(Collections.nCopies(cantidad, new Strike(cliente, viaje)));
	}
}
