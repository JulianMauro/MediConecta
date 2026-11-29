package com.mediconecta.modulos.reportes.csv;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.mediconecta.modulos.reportes.dto.FilaRanking;
import com.mediconecta.modulos.reportes.dto.Indicador;
import com.mediconecta.modulos.reportes.dto.PuntoSerie;
import com.mediconecta.modulos.reportes.dto.ReporteTabular;

/**
 * Pasa una tabla de un reporte a CSV. El nombre de la tabla es "indicadores", "series.&lt;clave&gt;"
 * o "rankings.&lt;clave&gt;". Una serie apilada ("series.tickets") junta todas las que empiezan con
 * ese prefijo, una columna cada una. Se genera en el backend para exportar todas las filas del
 * rango, no solo lo que se ve, y con el mismo calculo que la pantalla.
 */
public final class ExportadorCsv {

	private ExportadorCsv() {
	}

	public static byte[] tabla(ReporteTabular reporte, String tabla) {
		if (tabla == null || tabla.isBlank()) {
			throw invalido("falta 'tabla' (indicadores, series.<clave> o rankings.<clave>)");
		}
		if (tabla.equals("indicadores")) {
			return indicadores(reporte.indicadores());
		}
		if (tabla.startsWith("series.")) {
			return series(reporte.series(), tabla.substring("series.".length()));
		}
		if (tabla.startsWith("rankings.")) {
			List<FilaRanking> filas = reporte.rankings().get(tabla.substring("rankings.".length()));
			if (filas == null) {
				throw invalido("no existe la tabla '" + tabla + "'");
			}
			List<List<String>> out = new ArrayList<>();
			filas.forEach(f -> out.add(List.of(f.etiqueta(), EscritorCsv.numero(f.valor()))));
			return EscritorCsv.escribir(List.of("etiqueta", "valor"), out);
		}
		throw invalido("no existe la tabla '" + tabla + "'");
	}

	private static byte[] indicadores(Map<String, Indicador> indicadores) {
		List<List<String>> filas = new ArrayList<>();
		indicadores.forEach((clave, i) -> filas.add(List.of(clave, EscritorCsv.numero(i.valor()),
				EscritorCsv.numero(i.anterior()),
				i.variacion() == null ? "" : EscritorCsv.numero(BigDecimal.valueOf(i.variacion())))));
		return EscritorCsv.escribir(List.of("indicador", "valor", "periodo_anterior", "variacion"), filas);
	}

	private static byte[] series(Map<String, List<PuntoSerie>> series, String clave) {
		Map<String, List<PuntoSerie>> elegidas = new LinkedHashMap<>();
		if (series.containsKey(clave)) {
			elegidas.put("valor", series.get(clave));
		} else {
			series.forEach((k, v) -> {
				if (k.startsWith(clave + ".")) {
					elegidas.put(k.substring(clave.length() + 1), v);
				}
			});
		}
		if (elegidas.isEmpty()) {
			throw invalido("no existe la tabla 'series." + clave + "'");
		}
		List<String> encabezado = new ArrayList<>();
		encabezado.add("periodo");
		encabezado.addAll(elegidas.keySet());

		List<List<String>> filas = new ArrayList<>();
		int n = elegidas.values().iterator().next().size();
		for (int i = 0; i < n; i++) {
			List<String> fila = new ArrayList<>();
			fila.add(elegidas.values().iterator().next().get(i).periodo());
			for (List<PuntoSerie> serie : elegidas.values()) {
				fila.add(EscritorCsv.numero(serie.get(i).valor()));
			}
			filas.add(fila);
		}
		return EscritorCsv.escribir(encabezado, filas);
	}

	private static ResponseStatusException invalido(String mensaje) {
		return new ResponseStatusException(HttpStatus.BAD_REQUEST, mensaje);
	}
}
