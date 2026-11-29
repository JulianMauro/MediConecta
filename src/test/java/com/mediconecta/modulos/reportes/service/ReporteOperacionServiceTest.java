package com.mediconecta.modulos.reportes.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import com.mediconecta.modulos.reportes.dto.OperacionResponse;
import com.mediconecta.modulos.reportes.dto.PuntoSerie;
import com.mediconecta.modulos.reportes.dto.ViajeFila;
import com.mediconecta.modulos.reportes.repository.ReporteRepository;

class ReporteOperacionServiceTest {

	private static final ZoneId BA = ZoneId.of("America/Argentina/Buenos_Aires");

	private final ReporteRepository repo = mock(ReporteRepository.class);
	private final ReporteOperacionService service = new ReporteOperacionService(repo);

	private static RangoFechas rango(String desde, String hasta) {
		return RangoFechas.de(desde, hasta, "DIA", BA, 366);
	}

	private static ViajeFila viaje(long id, String inicio, String fin, boolean excedio, Long destinoId) {
		return new ViajeFila(id, Instant.parse(inicio), fin == null ? null : Instant.parse(fin), excedio, false,
				1L, "Plaza", destinoId, destinoId == null ? null : "Facultad", 1L, "Pase diario", id, id);
	}

	private static BigDecimal valorDe(List<PuntoSerie> serie, String periodo) {
		return serie.stream().filter(p -> p.periodo().equals(periodo)).findFirst().orElseThrow().valor();
	}

	@Test
	void percentilesConUnoDosYCienValores() {
		assertThat(Estadistica.mediana(List.of(7))).isEqualTo(7.0);
		assertThat(Estadistica.percentil(List.of(7), 90)).isEqualTo(7.0);
		assertThat(Estadistica.mediana(List.of(10, 20))).isEqualTo(10.0);
		assertThat(Estadistica.percentil(List.of(10, 20), 90)).isEqualTo(20.0);
		List<Integer> cien = IntStream.rangeClosed(1, 100).boxed().toList();
		assertThat(Estadistica.mediana(cien)).isEqualTo(50.0);
		assertThat(Estadistica.percentil(cien, 90)).isEqualTo(90.0);
		assertThat(Estadistica.promedio(List.<Integer>of())).isNull();
	}

	@Test
	void unRangoSinViajesDaSeriesConCerosYNoErrores() {
		when(repo.viajesEntre(any(), any(), anyBoolean())).thenReturn(List.of());
		when(repo.usuariosEnViajeEntre(any(), any())).thenReturn(List.of());

		OperacionResponse r = service.operacion(rango("2026-11-01", "2026-11-03"), false, false);

		assertThat(r.series().get("viajesPorPeriodo")).hasSize(3).allMatch(p -> p.valor().signum() == 0);
		assertThat(r.indicadores().get("viajes").valor()).isEqualByComparingTo("0");
		assertThat(r.indicadores().get("duracionPromedioMin").valor()).isNull();
		assertThat(r.indicadores().get("viajes").anterior()).isNull();
		assertThat(r.rankings().get("rutas")).isEmpty();
		assertThat(r.mapaCalor()).hasNumberOfRows(7);
	}

	@Test
	void unViajeDeLas2350AlasMediaNocheCaeEnElDiaEnQueEmpezo() {
		// 23:50 del 1/11 en Buenos Aires hasta 00:20 del 2/11 (02:50 y 03:20 UTC)
		when(repo.viajesEntre(any(), any(), anyBoolean())).thenReturn(
				List.of(viaje(1, "2026-11-02T02:50:00Z", "2026-11-02T03:20:00Z", true, 2L)));
		when(repo.usuariosEnViajeEntre(any(), any())).thenReturn(List.of());

		OperacionResponse r = service.operacion(rango("2026-11-01", "2026-11-02"), false, false);

		assertThat(valorDe(r.series().get("viajesPorPeriodo"), "2026-11-01")).isEqualByComparingTo("1");
		assertThat(valorDe(r.series().get("viajesPorPeriodo"), "2026-11-02")).isEqualByComparingTo("0");
		// 1/11/2026 es domingo (indice 6), hora 23
		assertThat(r.mapaCalor()[6][23]).isEqualTo(1);
	}

	@Test
	void unViajeEnCursoCuentaComoViajeIniciadoPeroNoEntraEnLaDuracionNiEnLasRutas() {
		List<ViajeFila> filas = new ArrayList<>();
		filas.add(viaje(1, "2026-11-01T13:00:00Z", "2026-11-01T13:20:00Z", false, 2L)); // 20 min
		filas.add(viaje(2, "2026-11-01T14:00:00Z", null, false, null)); // en curso
		when(repo.viajesEntre(any(), any(), anyBoolean())).thenReturn(filas);
		when(repo.usuariosEnViajeEntre(any(), any())).thenReturn(List.of());

		OperacionResponse r = service.operacion(rango("2026-11-01", "2026-11-01"), false, false);

		assertThat(r.indicadores().get("viajes").valor()).isEqualByComparingTo("2");
		assertThat(r.indicadores().get("duracionPromedioMin").valor()).isEqualByComparingTo("20");
		assertThat(r.rankings().get("origenes").get(0).valor()).isEqualByComparingTo("2");
		assertThat(r.rankings().get("destinos").get(0).valor()).isEqualByComparingTo("1");
		assertThat(r.rankings().get("rutas")).hasSize(1);
	}

	@Test
	void conComparacionElIndicadorTraeElPeriodoAnteriorYBaseCeroEsNuevo() {
		when(repo.viajesEntre(any(), any(), anyBoolean())).thenReturn(
				List.of(viaje(1, "2026-11-08T13:00:00Z", "2026-11-08T13:10:00Z", false, 2L)),
				List.of());
		when(repo.usuariosEnViajeEntre(any(), any())).thenReturn(List.of());

		OperacionResponse r = service.operacion(rango("2026-11-08", "2026-11-14"), true, false);

		assertThat(r.indicadores().get("viajes").anterior()).isEqualByComparingTo("0");
		assertThat(r.indicadores().get("viajes").nuevo()).isTrue();
		assertThat(r.rango().comparado()).isTrue();
	}

	@Test
	void elBalanceEstacionRestaSalidasYSumaLlegadas() {
		when(repo.viajesEntre(any(), any(), anyBoolean())).thenReturn(List.of(
				viaje(1, "2026-11-01T13:00:00Z", "2026-11-01T13:10:00Z", false, 2L),
				viaje(2, "2026-11-01T14:00:00Z", "2026-11-01T14:10:00Z", false, 2L)));
		when(repo.usuariosEnViajeEntre(any(), any())).thenReturn(List.of());

		OperacionResponse r = service.operacion(rango("2026-11-01", "2026-11-01"), false, false);

		var balance = r.rankings().get("balanceEstaciones");
		assertThat(balance.get(0).etiqueta()).isEqualTo("Plaza");
		assertThat(balance.get(0).valor()).isEqualByComparingTo("-2");
		assertThat(balance.get(1).valor()).isEqualByComparingTo("2");
	}
}
