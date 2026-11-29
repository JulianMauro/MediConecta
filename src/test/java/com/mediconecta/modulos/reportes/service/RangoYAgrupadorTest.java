package com.mediconecta.modulos.reportes.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import com.mediconecta.modulos.reportes.dto.Indicador;

class RangoYAgrupadorTest {

	private static final ZoneId BA = ZoneId.of("America/Argentina/Buenos_Aires");

	private static RangoFechas rango(String desde, String hasta, String agrupar) {
		return RangoFechas.de(desde, hasta, agrupar, BA, 366);
	}

	@Test
	void unRangoInvertidoEsUn400() {
		assertThatThrownBy(() -> rango("2026-11-10", "2026-11-01", null))
				.isInstanceOf(ResponseStatusException.class)
				.hasMessageContaining("posterior");
	}

	@Test
	void unRangoMasLargoQueElTopeEsUn400() {
		assertThatThrownBy(() -> RangoFechas.de("2025-01-01", "2026-11-01", null, BA, 366))
				.isInstanceOf(ResponseStatusException.class)
				.hasMessageContaining("maximo");
	}

	@Test
	void unaFechaMalEscritaEsUn400() {
		assertThatThrownBy(() -> rango("14/11/2026", "2026-11-14", null))
				.isInstanceOf(ResponseStatusException.class);
		assertThatThrownBy(() -> rango("2026-11-01", "2026-11-14", "QUINCENA"))
				.isInstanceOf(ResponseStatusException.class);
	}

	@Test
	void hastaEsInclusivoYSeConvierteConLaZonaDeLosReportes() {
		RangoFechas r = rango("2026-11-01", "2026-11-01", null);
		// medianoche de Buenos Aires = 03:00 UTC
		assertThat(r.desdeInstante()).isEqualTo(Instant.parse("2026-11-01T03:00:00Z"));
		assertThat(r.hastaInstante()).isEqualTo(Instant.parse("2026-11-02T03:00:00Z"));
	}

	@Test
	void laAgrupacionSeEligeSolaSegunElRango() {
		assertThat(rango("2026-11-14", "2026-11-14", null).agrupar()).isEqualTo(Agrupacion.HORA);
		assertThat(rango("2026-11-01", "2026-11-14", null).agrupar()).isEqualTo(Agrupacion.DIA);
		assertThat(rango("2026-08-01", "2026-11-14", null).agrupar()).isEqualTo(Agrupacion.SEMANA);
		assertThat(rango("2026-01-01", "2026-11-14", null).agrupar()).isEqualTo(Agrupacion.MES);
		assertThat(rango("2026-11-01", "2026-11-14", "hora").agrupar()).isEqualTo(Agrupacion.HORA);
	}

	@Test
	void elRangoAnteriorTieneLaMismaCantidadDeDiasYTerminaJustoAntes() {
		RangoFechas anterior = rango("2026-11-08", "2026-11-14", null).anterior();
		assertThat(anterior.desde()).isEqualTo(LocalDate.parse("2026-11-01"));
		assertThat(anterior.hasta()).isEqualTo(LocalDate.parse("2026-11-07"));
	}

	@Test
	void unViajeDeLas2350CaeEnElDiaLocalEnQueEmpezoYNoEnElDeUtc() {
		// 23:50 del 1/11 en Buenos Aires = 02:50 del 2/11 en UTC
		Instant instante = Instant.parse("2026-11-02T02:50:00Z");
		assertThat(Agrupador.baldeDe(instante, BA, Agrupacion.DIA)).isEqualTo("2026-11-01");
		assertThat(Agrupador.baldeDe(instante, BA, Agrupacion.HORA)).isEqualTo("2026-11-01T23:00");
	}

	@Test
	void lasSemanasArrancanElLunes() {
		// 14/11/2026 es sabado; el lunes de esa semana es el 9
		Instant sabado = Instant.parse("2026-11-14T15:00:00Z");
		assertThat(Agrupador.baldeDe(sabado, BA, Agrupacion.SEMANA)).isEqualTo("2026-11-09");
		assertThat(Agrupador.baldeDe(sabado, BA, Agrupacion.MES)).isEqualTo("2026-11");
	}

	@Test
	void lasSeriesTraenTodosLosBaldesIncluidosLosVacios() {
		assertThat(Agrupador.baldes(rango("2026-11-01", "2026-11-04", "DIA")))
				.containsExactly("2026-11-01", "2026-11-02", "2026-11-03", "2026-11-04");
		assertThat(Agrupador.baldes(rango("2026-11-14", "2026-11-14", "HORA"))).hasSize(24);
		// del sabado 14/11 al martes 17/11 hay dos semanas ISO: la del 9 y la del 16
		assertThat(Agrupador.baldes(rango("2026-11-14", "2026-11-17", "SEMANA")))
				.containsExactly("2026-11-09", "2026-11-16");
		assertThat(Agrupador.baldes(rango("2026-09-20", "2026-11-14", "MES")))
				.containsExactly("2026-09", "2026-10", "2026-11");
	}

	@Test
	void laVariacionConBaseCeroEsNuevoYNoInfinito() {
		Indicador nuevo = Indicador.de(5, 0);
		assertThat(nuevo.nuevo()).isTrue();
		assertThat(nuevo.variacion()).isNull();

		Indicador sinMovimiento = Indicador.de(0, 0);
		assertThat(sinMovimiento.nuevo()).isFalse();
		assertThat(sinMovimiento.variacion()).isNull();

		assertThat(Indicador.de(112, 100).variacion()).isEqualTo(0.12);
		assertThat(Indicador.de(new BigDecimal("90.00"), new BigDecimal("100.00")).variacion()).isEqualTo(-0.1);
	}
}
