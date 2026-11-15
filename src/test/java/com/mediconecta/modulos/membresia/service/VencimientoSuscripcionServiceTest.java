package com.mediconecta.modulos.membresia.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.mediconecta.modulos.auditoria.service.AuditoriaService;
import com.mediconecta.modulos.membresia.entity.EstadoSuscripcion;
import com.mediconecta.modulos.membresia.entity.Membresia;
import com.mediconecta.modulos.membresia.entity.SuscripcionUsuario;
import com.mediconecta.modulos.membresia.repository.SuscripcionUsuarioRepository;
import com.mediconecta.modulos.notificacion.entity.TipoNotificacion;
import com.mediconecta.modulos.notificacion.service.NotificacionService;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.testutil.Datos;

@ExtendWith(MockitoExtension.class)
class VencimientoSuscripcionServiceTest {

	@Mock
	private SuscripcionUsuarioRepository repository;
	@Mock
	private NotificacionService notificacionService;
	@Mock
	private AuditoriaService auditoriaService;

	private VencimientoSuscripcionService service;
	private Usuario cliente;
	private Membresia plan;

	@BeforeEach
	void setUp() {
		service = new VencimientoSuscripcionService(repository, notificacionService, auditoriaService, 3);
		cliente = Datos.cliente(10L);
		plan = Datos.membresia();
	}

	private SuscripcionUsuario suscripcion(long id, Instant inicio, Instant fin) {
		return Datos.conId(new SuscripcionUsuario(cliente, plan, inicio, fin), id);
	}

	@Test
	void unaSuscripcionVencidaPasaAVencidaYAvisaAlUsuario() {
		Instant ahora = Instant.now();
		SuscripcionUsuario vieja = suscripcion(1L, ahora.minus(40, ChronoUnit.DAYS), ahora.minus(1, ChronoUnit.HOURS));
		when(repository.vencidasAl(any())).thenReturn(List.of(vieja));
		when(repository.porVencerSinAviso(any(), any())).thenReturn(List.of());
		when(repository.findByUsuarioId(10L)).thenReturn(List.of(vieja));

		var resultado = service.procesar();

		assertThat(vieja.getEstado()).isEqualTo(EstadoSuscripcion.VENCIDA);
		assertThat(resultado.vencidas()).isEqualTo(1);
		verify(notificacionService).crear(eq(cliente), eq(null), eq(TipoNotificacion.PLAN_VENCIDO), any());
	}

	@Test
	void unPlanPorVencerAvisaUnaSolaVez() {
		Instant ahora = Instant.now();
		SuscripcionUsuario porVencer = suscripcion(2L, ahora.minus(27, ChronoUnit.DAYS), ahora.plus(2, ChronoUnit.DAYS));
		when(repository.vencidasAl(any())).thenReturn(List.of());
		when(repository.porVencerSinAviso(any(), any())).thenReturn(List.of(porVencer));
		when(repository.findByUsuarioId(10L)).thenReturn(List.of(porVencer));

		var resultado = service.procesar();

		assertThat(resultado.avisosPrevios()).isEqualTo(1);
		assertThat(porVencer.isAvisoVencimientoEnviado()).isTrue();
		verify(notificacionService).crear(eq(cliente), eq(null), eq(TipoNotificacion.PLAN_POR_VENCER), any());
	}

	@Test
	void siYaTieneElProximoPlanNoSeAvisaPeroSeMarcaComoAvisado() {
		Instant ahora = Instant.now();
		SuscripcionUsuario actual = suscripcion(3L, ahora.minus(27, ChronoUnit.DAYS), ahora.plus(2, ChronoUnit.DAYS));
		SuscripcionUsuario siguiente = suscripcion(4L, actual.getFechaFin(), actual.getFechaFin().plus(30, ChronoUnit.DAYS));
		when(repository.vencidasAl(any())).thenReturn(List.of());
		when(repository.porVencerSinAviso(any(), any())).thenReturn(List.of(actual));
		when(repository.findByUsuarioId(10L)).thenReturn(List.of(actual, siguiente));

		var resultado = service.procesar();

		assertThat(resultado.avisosPrevios()).isZero();
		verify(notificacionService, never()).crear(any(), any(), eq(TipoNotificacion.PLAN_POR_VENCER), any());
	}
}
