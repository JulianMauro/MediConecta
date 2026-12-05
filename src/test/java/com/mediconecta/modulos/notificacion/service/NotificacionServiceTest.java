package com.mediconecta.modulos.notificacion.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.mediconecta.modulos.notificacion.entity.Notificacion;
import com.mediconecta.modulos.notificacion.entity.TipoNotificacion;
import com.mediconecta.modulos.notificacion.repository.NotificacionRepository;
import com.mediconecta.testutil.Datos;

class NotificacionServiceTest {

	private final NotificacionRepository repository = mock(NotificacionRepository.class);
	private final NotificacionService service = new NotificacionService(repository);
	private final Notificacion notificacion = Datos.conId(
			new Notificacion(Datos.cliente(10L), null, TipoNotificacion.STRIKE, "hola"), 1L);

	@Test
	void soloElDuenoLaMarcaComoLeida() {
		when(repository.findById(1L)).thenReturn(Optional.of(notificacion));

		assertThatThrownBy(() -> service.marcarLeida(11L, 1L)).hasMessageContaining("403");
		assertThat(notificacion.isLeida()).isFalse();

		assertThat(service.marcarLeida(10L, 1L).leida()).isTrue();
		assertThat(notificacion.isLeida()).isTrue();
	}

	@Test
	void unaInexistenteDa404() {
		assertThatThrownBy(() -> service.marcarLeida(10L, 2L)).hasMessageContaining("404");
	}
}
