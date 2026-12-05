package com.mediconecta.modulos.estacion.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import com.mediconecta.modulos.estacion.dto.AnclajeRequest;
import com.mediconecta.modulos.estacion.entity.Anclaje;
import com.mediconecta.modulos.estacion.entity.EstadoDock;
import com.mediconecta.modulos.estacion.repository.AnclajeRepository;
import com.mediconecta.testutil.Datos;

@ExtendWith(MockitoExtension.class)
class AnclajeServiceTest {

	@Mock
	private AnclajeRepository anclajeRepository;
	@Mock
	private EstacionService estacionService;

	private AnclajeService anclajeService;

	@BeforeEach
	void setUp() {
		anclajeService = new AnclajeService(anclajeRepository, estacionService);
	}

	@Test
	void marcarFueraDeServicioUnAnclajeLibre() {
		Anclaje anclaje = Datos.anclajeLibre(5L);
		when(anclajeRepository.findById(5L)).thenReturn(Optional.of(anclaje));

		anclajeService.marcarFueraServicio(5L);

		assertThat(anclaje.getEstado()).isEqualTo(EstadoDock.FUERA_SERVICIO);
	}

	/** Si no, la bici queda anclada en un anclaje que la estacion da por roto. */
	@Test
	void marcarFueraDeServicioUnAnclajeOcupadoDevuelve409() {
		Anclaje anclaje = Datos.anclajeLibre(5L);
		anclaje.ocupar();
		when(anclajeRepository.findById(5L)).thenReturn(Optional.of(anclaje));

		assertThatThrownBy(() -> anclajeService.marcarFueraServicio(5L))
				.isInstanceOf(ResponseStatusException.class)
				.hasMessageContaining("ocupado");
		assertThat(anclaje.getEstado()).isEqualTo(EstadoDock.OCUPADO);
	}

	@Test
	void habilitarUnAnclajeRotoLoDejaLibrePeroUnoOcupadoNoSeToca() {
		Anclaje roto = Datos.anclajeLibre(5L);
		roto.marcarFueraServicio();
		Anclaje ocupado = Datos.anclajeLibre(6L);
		ocupado.ocupar();
		when(anclajeRepository.findById(5L)).thenReturn(Optional.of(roto));
		when(anclajeRepository.findById(6L)).thenReturn(Optional.of(ocupado));

		anclajeService.habilitar(5L);

		assertThat(roto.getEstado()).isEqualTo(EstadoDock.LIBRE);
		assertThatThrownBy(() -> anclajeService.habilitar(6L)).hasMessageContaining("ocupado");
		assertThat(ocupado.getEstado()).isEqualTo(EstadoDock.OCUPADO);
	}

	/** La estacion de prueba tiene lugar para 6. */
	@Test
	void seAgreganAnclajesHastaLlegarALaCapacidad() {
		when(estacionService.buscar(1L)).thenReturn(Datos.anclajeLibre(5L).getEstacion());
		when(anclajeRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
		when(anclajeRepository.countByEstacionId(1L)).thenReturn(5L, 6L);

		assertThat(anclajeService.agregar(1L, new AnclajeRequest(6)).numero()).isEqualTo(6);
		assertThatThrownBy(() -> anclajeService.agregar(1L, new AnclajeRequest(7))).hasMessageContaining("capacidad maxima");
	}

	@Test
	void noSeRepiteElNumeroDentroDeLaEstacion() {
		when(estacionService.buscar(1L)).thenReturn(Datos.anclajeLibre(5L).getEstacion());
		when(anclajeRepository.existsByEstacionIdAndNumero(1L, 3)).thenReturn(true);

		assertThatThrownBy(() -> anclajeService.agregar(1L, new AnclajeRequest(3))).hasMessageContaining("ya existe");
	}

	@Test
	void unAnclajeInexistenteDa404() {
		assertThatThrownBy(() -> anclajeService.habilitar(8L)).hasMessageContaining("404");
	}
}
