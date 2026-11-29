package com.mediconecta.modulos.reportes.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mediconecta.modulos.reportes.dto.FilaRanking;
import com.mediconecta.modulos.reportes.dto.Indicador;
import com.mediconecta.modulos.reportes.dto.OperacionResponse;
import com.mediconecta.modulos.reportes.dto.PuntoSerie;
import com.mediconecta.modulos.reportes.dto.RangoDto;
import com.mediconecta.modulos.reportes.dto.ViajeFila;
import com.mediconecta.modulos.reportes.repository.ReporteRepository;

/**
 * Reporte de operacion. Trae los viajes del rango como proyeccion y agrupa en Java (ver Agrupador):
 * con el volumen esperado, miles de viajes por mes, alcanza y es portable a h2.
 */
@Service
@Transactional(readOnly = true)
public class ReporteOperacionService {

	private static final int TOP = 10;

	/** Limites superiores (minutos) de los baldes del histograma de duracion; el ultimo es "mas de". */
	private static final int[] CORTES_DURACION = { 5, 10, 20, 30, 45, 60 };

	private final ReporteRepository repositorio;

	public ReporteOperacionService(ReporteRepository repositorio) {
		this.repositorio = repositorio;
	}

	/** Resumen numerico de un conjunto de viajes, para el periodo pedido y el anterior. */
	record Metricas(long viajes, Double promedio, Double mediana, Double p90, Double pctExceso, Double pctCondonado) {

		static Metricas de(List<ViajeFila> filas) {
			List<Double> duraciones = filas.stream().map(ViajeFila::duracionMinutos).filter(d -> d != null).toList();
			long cerrados = duraciones.size();
			long excedidos = filas.stream().filter(f -> f.fechaFin() != null && f.excedioTiempo()).count();
			long condonados = filas.stream().filter(f -> f.excedioTiempo() && f.excesoCondonado()).count();
			return new Metricas(
					filas.size(),
					Estadistica.promedio(duraciones),
					Estadistica.mediana(duraciones),
					Estadistica.percentil(duraciones, 90),
					cerrados == 0 ? null : 100.0 * excedidos / cerrados,
					excedidos == 0 ? null : 100.0 * condonados / excedidos);
		}
	}

	public OperacionResponse operacion(RangoFechas rango, boolean comparar, boolean incluirPrueba) {
		ZoneId zona = rango.zona();
		List<ViajeFila> viajes = repositorio.viajesEntre(rango.desdeInstante(), rango.hastaInstante(), incluirPrueba);
		Metricas actual = Metricas.de(viajes);
		Metricas previo = null;
		if (comparar) {
			RangoFechas anterior = rango.anterior();
			previo = Metricas.de(repositorio.viajesEntre(anterior.desdeInstante(), anterior.hastaInstante(), incluirPrueba));
		}

		Map<String, Indicador> indicadores = new LinkedHashMap<>();
		indicadores.put("viajes", comparar
				? Indicador.de(actual.viajes(), previo.viajes())
				: Indicador.sinComparar(BigDecimal.valueOf(actual.viajes())));
		indicadores.put("duracionPromedioMin", indicador(actual.promedio(), comparar ? previo.promedio() : null, comparar));
		indicadores.put("duracionMedianaMin", indicador(actual.mediana(), comparar ? previo.mediana() : null, comparar));
		indicadores.put("duracionP90Min", indicador(actual.p90(), comparar ? previo.p90() : null, comparar));
		indicadores.put("pctExceso", indicador(actual.pctExceso(), comparar ? previo.pctExceso() : null, comparar));
		indicadores.put("pctExcesoCondonado",
				indicador(actual.pctCondonado(), comparar ? previo.pctCondonado() : null, comparar));

		Map<String, List<PuntoSerie>> series = new LinkedHashMap<>();
		series.put("viajesPorPeriodo", serie(rango, viajes, f -> true));
		series.put("viajesConExceso", serie(rango, viajes, f -> f.fechaFin() != null && f.excedioTiempo()));
		series.put("usuariosEnViaje", usuariosEnViaje(rango));

		Map<String, List<FilaRanking>> rankings = new LinkedHashMap<>();
		rankings.put("origenes", top(viajes.stream(), ViajeFila::origenId, ViajeFila::origenNombre));
		rankings.put("destinos", top(viajes.stream().filter(f -> f.destinoId() != null), ViajeFila::destinoId,
				ViajeFila::destinoNombre));
		rankings.put("rutas", rutas(viajes));
		rankings.put("balanceEstaciones", balance(viajes));
		rankings.put("viajesPorPlan", todos(viajes.stream(), ViajeFila::membresiaId, ViajeFila::membresiaNombre));

		rankings.put("histogramaDuracion", histograma(viajes));

		return new OperacionResponse(RangoDto.de(rango, comparar), indicadores, series, rankings,
				mapaCalor(viajes, zona));
	}

	private static Indicador indicador(Double valor, Double anterior, boolean comparar) {
		return Indicador.de(valor, anterior, comparar);
	}

	/** Cantidad de viajes que cumplen el filtro por balde de inicio, con 0 en los baldes sin viajes. */
	private static List<PuntoSerie> serie(RangoFechas rango, List<ViajeFila> viajes,
			java.util.function.Predicate<ViajeFila> filtro) {
		Map<String, Long> conteo = new LinkedHashMap<>();
		Agrupador.baldes(rango).forEach(b -> conteo.put(b, 0L));
		for (ViajeFila f : viajes) {
			if (filtro.test(f)) {
				conteo.merge(Agrupador.baldeDe(f.fechaInicio(), rango.zona(), rango.agrupar()), 1L, Long::sum);
			}
		}
		return conteo.entrySet().stream()
				.map(e -> new PuntoSerie(e.getKey(), BigDecimal.valueOf(e.getValue())))
				.toList();
	}

	/**
	 * Maximo de usuarios en viaje por balde. Solo los baldes con foto: que no se haya guardado una
	 * foto no significa que hubiera 0 usuarios, y dibujar un 0 mentiria.
	 */
	private List<PuntoSerie> usuariosEnViaje(RangoFechas rango) {
		Map<String, Long> maximos = new java.util.TreeMap<>();
		for (Object[] fila : repositorio.usuariosEnViajeEntre(rango.desdeInstante(), rango.hastaInstante())) {
			String balde = Agrupador.baldeDe((Instant) fila[0], rango.zona(), rango.agrupar());
			maximos.merge(balde, ((Number) fila[1]).longValue(), Math::max);
		}
		return maximos.entrySet().stream()
				.map(e -> new PuntoSerie(e.getKey(), BigDecimal.valueOf(e.getValue())))
				.toList();
	}

	private static List<FilaRanking> top(java.util.stream.Stream<ViajeFila> viajes, Function<ViajeFila, Long> id,
			Function<ViajeFila, String> nombre) {
		return todos(viajes, id, nombre).stream().limit(TOP).toList();
	}

	private static List<FilaRanking> todos(java.util.stream.Stream<ViajeFila> viajes, Function<ViajeFila, Long> id,
			Function<ViajeFila, String> nombre) {
		Map<Long, String> nombres = new LinkedHashMap<>();
		Map<Long, Long> conteo = viajes.peek(f -> nombres.putIfAbsent(id.apply(f), nombre.apply(f)))
				.collect(Collectors.groupingBy(id, Collectors.counting()));
		return conteo.entrySet().stream()
				.sorted(Map.Entry.<Long, Long>comparingByValue().reversed().thenComparing(e -> nombres.get(e.getKey())))
				.map(e -> new FilaRanking(e.getKey(), nombres.get(e.getKey()), BigDecimal.valueOf(e.getValue())))
				.toList();
	}

	private record Ruta(Long origenId, Long destinoId, String etiqueta) {
	}

	/** Pares origen -> destino de los viajes cerrados; uno en curso todavia no tiene ruta. */
	private static List<FilaRanking> rutas(List<ViajeFila> viajes) {
		Map<Ruta, Long> conteo = viajes.stream()
				.filter(f -> f.destinoId() != null)
				.collect(Collectors.groupingBy(
						f -> new Ruta(f.origenId(), f.destinoId(), f.origenNombre() + " → " + f.destinoNombre()),
						Collectors.counting()));
		return conteo.entrySet().stream()
				.sorted(Map.Entry.<Ruta, Long>comparingByValue().reversed()
						.thenComparing(e -> e.getKey().etiqueta()))
				.limit(TOP)
				.map(e -> new FilaRanking(null, e.getKey().etiqueta(), BigDecimal.valueOf(e.getValue())))
				.toList();
	}

	/** Salidas menos llegadas por estacion: negativo = se esta vaciando. De menor a mayor, sin las que quedaron en 0. */
	private static List<FilaRanking> balance(List<ViajeFila> viajes) {
		Map<Long, String> nombres = new LinkedHashMap<>();
		Map<Long, Long> saldo = new LinkedHashMap<>();
		for (ViajeFila f : viajes) {
			if (f.destinoId() == null) {
				continue; // en curso: todavia no salio ni llego a ningun lado "para el balance"
			}
			nombres.putIfAbsent(f.origenId(), f.origenNombre());
			nombres.putIfAbsent(f.destinoId(), f.destinoNombre());
			saldo.merge(f.origenId(), -1L, Long::sum); // sale una bici
			saldo.merge(f.destinoId(), 1L, Long::sum); // llega una bici
		}
		List<FilaRanking> filas = new ArrayList<>();
		saldo.forEach((id, s) -> {
			if (s != 0) {
				filas.add(new FilaRanking(id, nombres.get(id), BigDecimal.valueOf(s)));
			}
		});
		filas.sort(Comparator.comparing(FilaRanking::valor));
		return filas;
	}

	/** 7 x 24: viajes por dia de la semana (0 = lunes) y hora del dia, en la zona de los reportes. */
	private static int[][] mapaCalor(List<ViajeFila> viajes, ZoneId zona) {
		int[][] mapa = new int[7][24];
		for (ViajeFila f : viajes) {
			LocalDateTime local = LocalDateTime.ofInstant(f.fechaInicio(), zona);
			mapa[local.getDayOfWeek().getValue() - 1][local.getHour()]++;
		}
		return mapa;
	}

	private static List<FilaRanking> histograma(List<ViajeFila> viajes) {
		long[] conteo = new long[CORTES_DURACION.length + 1];
		for (ViajeFila f : viajes) {
			Double d = f.duracionMinutos();
			if (d == null) {
				continue;
			}
			int i = 0;
			while (i < CORTES_DURACION.length && d >= CORTES_DURACION[i]) {
				i++;
			}
			conteo[i]++;
		}
		List<FilaRanking> puntos = new ArrayList<>();
		for (int i = 0; i < conteo.length; i++) {
			String etiqueta = i == 0 ? "< " + CORTES_DURACION[0] + " min"
					: i == CORTES_DURACION.length ? "≥ " + CORTES_DURACION[i - 1] + " min"
							: CORTES_DURACION[i - 1] + "–" + CORTES_DURACION[i] + " min";
			puntos.add(new FilaRanking(null, etiqueta, BigDecimal.valueOf(conteo[i])));
		}
		return puntos;
	}
}
