package com.mediconecta.modulos.reportes.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import com.mediconecta.modulos.reportes.dto.FilaRanking;
import com.mediconecta.modulos.reportes.dto.Indicador;
import com.mediconecta.modulos.reportes.dto.PuntoSerie;
import com.mediconecta.modulos.reportes.dto.RangoDto;
import com.mediconecta.modulos.reportes.dto.ReporteResponse;

/**
 * Lo que comparten los reportes por area: el resultado de calcular un rango y como se arma la
 * respuesta con (o sin) el periodo anterior, mas los helpers para armar series y filas.
 */
final class Armado {

	private Armado() {
	}

	/**
	 * Resultado de calcular un rango. {@code valores} son los indicadores; los {@code puntuales}
	 * describen el estado de ahora (vigentes, paradas) y no se comparan con el periodo anterior
	 * porque no dependen del rango.
	 */
	record Calculo(Map<String, Double> valores, Set<String> puntuales, Map<String, List<PuntoSerie>> series,
			Map<String, List<FilaRanking>> rankings) {
	}

	static ReporteResponse armar(RangoFechas rango, boolean comparar, Function<RangoFechas, Calculo> calcular) {
		Calculo actual = calcular.apply(rango);
		Calculo previo = comparar ? calcular.apply(rango.anterior()) : null;

		Map<String, Indicador> indicadores = new LinkedHashMap<>();
		actual.valores().forEach((clave, valor) -> {
			boolean compara = comparar && !actual.puntuales().contains(clave);
			indicadores.put(clave, Indicador.de(valor, compara ? previo.valores().get(clave) : null, compara));
		});
		return new ReporteResponse(RangoDto.de(rango, comparar), indicadores, actual.series(), actual.rankings());
	}

	// ---------- series ----------

	/** Cantidad de items por balde, con 0 en los baldes vacios. */
	static <T> List<PuntoSerie> contar(RangoFechas rango, Collection<T> items, Function<T, Instant> instante) {
		return sumar(rango, items, instante, x -> BigDecimal.ONE);
	}

	static <T> List<PuntoSerie> sumar(RangoFechas rango, Collection<T> items, Function<T, Instant> instante,
			Function<T, BigDecimal> valor) {
		Map<String, BigDecimal> acumulado = new LinkedHashMap<>();
		Agrupador.baldes(rango).forEach(b -> acumulado.put(b, BigDecimal.ZERO));
		for (T item : items) {
			Instant i = instante.apply(item);
			if (i != null) {
				acumulado.merge(Agrupador.baldeDe(i, rango.zona(), rango.agrupar()), valor.apply(item), BigDecimal::add);
			}
		}
		return acumulado.entrySet().stream().map(e -> new PuntoSerie(e.getKey(), e.getValue())).toList();
	}

	static boolean dentro(Instant i, Instant desde, Instant hasta) {
		return i != null && !i.isBefore(desde) && i.isBefore(hasta);
	}

	// ---------- filas ----------

	static FilaRanking fila(Long id, String etiqueta, long valor) {
		return new FilaRanking(id, etiqueta, BigDecimal.valueOf(valor));
	}

	static Double porcentaje(long parte, long total) {
		return total == 0 ? null : 100.0 * parte / total;
	}

	static Double dinero(BigDecimal monto) {
		return monto.doubleValue();
	}
}
