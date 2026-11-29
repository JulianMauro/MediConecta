package com.mediconecta.modulos.reportes.service;

import static com.mediconecta.modulos.reportes.service.Armado.contar;
import static com.mediconecta.modulos.reportes.service.Armado.dentro;
import static com.mediconecta.modulos.reportes.service.Armado.fila;
import static com.mediconecta.modulos.reportes.service.Armado.porcentaje;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mediconecta.modulos.membresia.entity.EstadoSuscripcion;
import com.mediconecta.modulos.pago.entity.ConceptoPago;
import com.mediconecta.modulos.pago.entity.EstadoPago;
import com.mediconecta.modulos.reportes.dto.FilaRanking;
import com.mediconecta.modulos.reportes.dto.PuntoSerie;
import com.mediconecta.modulos.reportes.dto.ReporteResponse;
import com.mediconecta.modulos.reportes.repository.ReporteNegocioRepository;
import com.mediconecta.modulos.reportes.repository.ReporteNegocioRepository.Conteo;
import com.mediconecta.modulos.reportes.repository.ReporteNegocioRepository.PagoFila;
import com.mediconecta.modulos.reportes.repository.ReporteNegocioRepository.SuscripcionFila;

/** Reporte comercial: cuanto se cobra, de que, y como evolucionan los planes. */
@Service
@Transactional(readOnly = true)
public class ReporteComercialService {

	/** Una renovacion es contratar otra suscripcion hasta 7 dias despues del vencimiento. */
	private static final Duration VENTANA_RENOVACION = Duration.ofDays(7);

	private final ReporteNegocioRepository repositorio;

	public ReporteComercialService(ReporteNegocioRepository repositorio) {
		this.repositorio = repositorio;
	}

	public ReporteResponse comercial(RangoFechas rango, boolean comparar, boolean incluirPrueba) {
		Instant ahora = Instant.now();
		return Armado.armar(rango, comparar, r -> calcular(r, ahora, incluirPrueba));
	}

	Armado.Calculo calcular(RangoFechas rango, Instant ahora, boolean incluirPrueba) {
		Instant desde = rango.desdeInstante();
		Instant hasta = rango.hastaInstante();

		List<PagoFila> resueltos = repositorio.pagosResueltosEntre(desde, hasta, incluirPrueba);
		List<PagoFila> pagados = resueltos.stream().filter(p -> p.estado() == EstadoPago.PAGADO).toList();
		long rechazados = resueltos.size() - pagados.size();
		BigDecimal recaudacion = suma(pagados);
		List<PagoFila> pagadosMembresia = pagados.stream().filter(p -> p.concepto() == ConceptoPago.MEMBRESIA).toList();
		List<PagoFila> pagadosExtra = pagados.stream().filter(p -> p.concepto() == ConceptoPago.TIEMPO_EXTRA).toList();

		List<SuscripcionFila> altas = repositorio.suscripcionesIniciadasEntre(desde, hasta, incluirPrueba);
		List<SuscripcionFila> canceladas = altas.stream().filter(s -> s.estado() == EstadoSuscripcion.CANCELADA).toList();
		List<Conteo> vigentes = repositorio.suscripcionesVigentesPorPlan(ahora, incluirPrueba);
		List<PagoFila> pendientes = repositorio.pagosPendientes(incluirPrueba);

		Map<String, Double> valores = new LinkedHashMap<>();
		valores.put("recaudacion", recaudacion.doubleValue());
		valores.put("recaudacionMembresias", suma(pagadosMembresia).doubleValue());
		valores.put("recaudacionTiempoExtra", suma(pagadosExtra).doubleValue());
		valores.put("pagosCobrados", (double) pagados.size());
		valores.put("ticketPromedio", pagados.isEmpty() ? null
				: recaudacion.divide(BigDecimal.valueOf(pagados.size()), 2, java.math.RoundingMode.HALF_UP).doubleValue());
		valores.put("tasaRechazoPct", porcentaje(rechazados, resueltos.size()));
		valores.put("altasSuscripciones", (double) altas.size());
		valores.put("cancelaciones", (double) canceladas.size());
		valores.put("renovacionPct", renovacion(desde, hasta, incluirPrueba));
		valores.put("conversionPct", conversion(desde, hasta, incluirPrueba));
		valores.put("suscripcionesVigentes", (double) vigentes.stream().mapToLong(Conteo::cantidad).sum());
		valores.put("pagosPendientes", (double) pendientes.size());

		Map<String, List<PuntoSerie>> series = new LinkedHashMap<>();
		series.put("recaudacion.MEMBRESIA", Armado.sumar(rango, pagadosMembresia, PagoFila::fechaResolucion, PagoFila::monto));
		series.put("recaudacion.TIEMPO_EXTRA", Armado.sumar(rango, pagadosExtra, PagoFila::fechaResolucion, PagoFila::monto));
		series.put("tasaRechazoPct", tasaRechazoPorPeriodo(rango, resueltos));
		series.put("altasSuscripciones", contar(rango, altas, SuscripcionFila::fechaInicio));
		series.put("cancelaciones", contar(rango, canceladas, SuscripcionFila::fechaInicio));

		Map<String, List<FilaRanking>> rankings = new LinkedHashMap<>();
		rankings.put("recaudacionPorPlan", recaudacionPorPlan(pagadosMembresia));
		rankings.put("pendientesPorAntiguedad", pendientesPorAntiguedad(pendientes, ahora));
		rankings.put("vigentesPorPlan", vigentes.stream().map(c -> fila(c.id(), c.etiqueta(), c.cantidad())).toList());

		return new Armado.Calculo(valores, Set.of("suscripcionesVigentes", "pagosPendientes"), series, rankings);
	}

	private static BigDecimal suma(List<PagoFila> pagos) {
		return pagos.stream().map(PagoFila::monto).reduce(BigDecimal.ZERO, BigDecimal::add);
	}

	/** De las suscripciones que vencieron en el rango, el porcentaje de usuarios que contrato otra dentro de los 7 dias. */
	private Double renovacion(Instant desde, Instant hasta, boolean incluirPrueba) {
		List<SuscripcionFila> vencieron = repositorio.suscripcionesQueVencenEntre(desde, hasta, incluirPrueba);
		if (vencieron.isEmpty()) {
			return null;
		}
		// las nuevas pueden empezar antes del vencimiento (renovacion anticipada) o hasta 7 dias despues
		List<SuscripcionFila> candidatas = repositorio.suscripcionesIniciadasEntre(desde.minus(Duration.ofDays(30)),
				hasta.plus(VENTANA_RENOVACION), incluirPrueba);
		long renovaron = vencieron.stream()
				.filter(v -> candidatas.stream().anyMatch(n -> n.usuarioId().equals(v.usuarioId())
						&& !n.id().equals(v.id())
						&& n.fechaInicio().isAfter(v.fechaInicio())
						&& !n.fechaInicio().isAfter(v.fechaFin().plus(VENTANA_RENOVACION))))
				.count();
		return porcentaje(renovaron, vencieron.size());
	}

	private Double conversion(Instant desde, Instant hasta, boolean incluirPrueba) {
		return porcentaje(repositorio.registradosConMembresiaPagada(desde, hasta, incluirPrueba),
				repositorio.usuariosRegistradosEntre(desde, hasta, incluirPrueba));
	}

	private static List<PuntoSerie> tasaRechazoPorPeriodo(RangoFechas rango, List<PagoFila> resueltos) {
		Map<String, long[]> conteo = new LinkedHashMap<>(); // [rechazados, total]
		Agrupador.baldes(rango).forEach(b -> conteo.put(b, new long[2]));
		for (PagoFila p : resueltos) {
			long[] c = conteo.get(Agrupador.baldeDe(p.fechaResolucion(), rango.zona(), rango.agrupar()));
			if (p.estado() == EstadoPago.RECHAZADO) {
				c[0]++;
			}
			c[1]++;
		}
		List<PuntoSerie> puntos = new ArrayList<>();
		conteo.forEach((balde, c) -> puntos.add(new PuntoSerie(balde,
				c[1] == 0 ? BigDecimal.ZERO : BigDecimal.valueOf(100.0 * c[0] / c[1]).setScale(1, java.math.RoundingMode.HALF_UP))));
		return puntos;
	}

	private static List<FilaRanking> recaudacionPorPlan(List<PagoFila> pagadosMembresia) {
		Map<Long, String> nombres = new LinkedHashMap<>();
		Map<Long, BigDecimal> total = new LinkedHashMap<>();
		for (PagoFila p : pagadosMembresia) {
			if (p.membresiaId() != null) {
				nombres.putIfAbsent(p.membresiaId(), p.membresiaNombre());
				total.merge(p.membresiaId(), p.monto(), BigDecimal::add);
			}
		}
		return total.entrySet().stream()
				.sorted(Map.Entry.<Long, BigDecimal>comparingByValue(Comparator.reverseOrder()))
				.map(e -> new FilaRanking(e.getKey(), nombres.get(e.getKey()), e.getValue()))
				.toList();
	}

	/** Pagos pendientes por cuanto hace que esperan: menos de 1 h, 1 a 24 h, 1 a 7 dias, mas de 7 dias. */
	private static List<FilaRanking> pendientesPorAntiguedad(List<PagoFila> pendientes, Instant ahora) {
		Map<String, Long> baldes = new LinkedHashMap<>();
		baldes.put("Menos de 1 h", 0L);
		baldes.put("1 a 24 h", 0L);
		baldes.put("1 a 7 días", 0L);
		baldes.put("Más de 7 días", 0L);
		for (PagoFila p : pendientes) {
			Duration espera = Duration.between(p.fechaCreacion(), ahora);
			String clave = espera.compareTo(Duration.ofHours(1)) < 0 ? "Menos de 1 h"
					: espera.compareTo(Duration.ofHours(24)) < 0 ? "1 a 24 h"
							: espera.compareTo(Duration.ofDays(7)) < 0 ? "1 a 7 días" : "Más de 7 días";
			baldes.merge(clave, 1L, Long::sum);
		}
		return baldes.entrySet().stream().map(e -> fila(null, e.getKey(), e.getValue())).collect(Collectors.toList());
	}
}
