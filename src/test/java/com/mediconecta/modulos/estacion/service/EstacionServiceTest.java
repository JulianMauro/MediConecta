package com.mediconecta.modulos.estacion.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.mediconecta.modulos.estacion.dto.EstacionRequest;
import com.mediconecta.modulos.estacion.dto.EstacionResponse;
import com.mediconecta.modulos.estacion.dto.EstacionUpdateRequest;
import com.mediconecta.modulos.estacion.entity.Estacion;
import com.mediconecta.modulos.estacion.repository.AnclajeRepository;
import com.mediconecta.modulos.estacion.repository.EstacionRepository;
import com.mediconecta.testutil.Datos;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EstacionServiceTest {

	@Mock
	private EstacionRepository estaciones;
	@Mock
	private AnclajeRepository anclajes;
	@Mock
	private GeocodingService geocoding;

	private EstacionService service;
	private Estacion estacion;

	@BeforeEach
	void preparar() {
		service = new EstacionService(estaciones, anclajes, geocoding);
		estacion = Datos.conId(new Estacion("Plaza", "Calle 1", -34.6, -58.4, 6), 1L);
		estacion.habilitar("EX-1", LocalDate.of(2027, 1, 1));
		when(estaciones.findById(1L)).thenReturn(Optional.of(estacion));
		when(estaciones.save(any())).thenAnswer(inv -> inv.getArgument(0));
		when(geocoding.geocodificar(any())).thenReturn(Optional.empty());
	}

	@Test
	void unaEstacionNuevaBuscaSusCoordenadasPorLaDireccion() {
		when(geocoding.geocodificar("Calle 9")).thenReturn(Optional.of(new Coordenadas(1, 2)));

		EstacionResponse creada = service.crear(new EstacionRequest("Nueva", "Calle 9", null, null, 4));

		assertThat(creada.latitud()).isEqualTo(1);
		assertThat(creada.longitud()).isEqualTo(2);
	}

	@Test
	void siYaTraeCoordenadasNoLasBuscaYSiNoLasEncuentraSeCreaIgual() {
		assertThat(service.crear(new EstacionRequest("A", "Calle 9", 5.0, 6.0, 4)).latitud()).isEqualTo(5);
		verify(geocoding, never()).geocodificar(any());

		assertThat(service.crear(new EstacionRequest("B", "Calle 9", null, null, 4)).latitud()).isNull();
	}

	@Test
	void mudarLaEstacionBorraLasCoordenadasYLaHabilitacionDelLugarAnterior() {
		EstacionResponse editada = service.actualizar(1L, new EstacionUpdateRequest("Plaza", "Calle 2", 6), null);

		assertThat(editada.latitud()).isNull();
		assertThat(editada.longitud()).isNull();
		assertThat(editada.habilitacionExpediente()).isNull();
	}

	@Test
	void cambiarSoloElNombreConservaLasCoordenadasYLaHabilitacion() {
		EstacionResponse editada = service.actualizar(1L, new EstacionUpdateRequest(" Otra ", " CALLE 1 ", 6), null);

		assertThat(editada.nombre()).isEqualTo("Otra");
		assertThat(editada.latitud()).isEqualTo(-34.6);
		assertThat(editada.habilitacionExpediente()).isEqualTo("EX-1");
	}

	@Test
	void laCapacidadPuedeIgualarALosAnclajesPeroNoSerMenor() {
		when(anclajes.countByEstacionId(1L)).thenReturn(4L);

		assertThat(service.actualizar(1L, new EstacionUpdateRequest("Plaza", "Calle 1", 4), null).capacidad()).isEqualTo(4);
		assertThatThrownBy(() -> service.actualizar(1L, new EstacionUpdateRequest("Plaza", "Calle 1", 3), null))
				.hasMessageContaining("ya tiene 4 anclajes");
		assertThat(estacion.getCapacidad()).isEqualTo(4);
	}

	@Test
	void recalcularCoordenadasAvisaSiNoSePudo() {
		assertThatThrownBy(() -> service.geocodificar(1L)).hasMessageContaining("422");

		when(geocoding.geocodificar("Calle 1")).thenReturn(Optional.of(new Coordenadas(1, 2)));
		assertThat(service.geocodificar(1L).latitud()).isEqualTo(1);
	}

	@Test
	void desactivarNoBorraYUnaInexistenteDa404() {
		service.desactivar(1L);

		assertThat(estacion.isActiva()).isFalse();
		verify(estaciones, never()).delete(any());
		assertThatThrownBy(() -> service.desactivar(2L)).hasMessageContaining("404");
	}
}
