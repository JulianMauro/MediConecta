package com.mediconecta.modulos.reportes.service;

import static com.mediconecta.modulos.reportes.service.Armado.contar;
import static com.mediconecta.modulos.reportes.service.Armado.dentro;
import static com.mediconecta.modulos.reportes.service.Armado.fila;
import static com.mediconecta.modulos.reportes.service.Armado.porcentaje;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mediconecta.modulos.reportes.dto.FilaRanking;
import com.mediconecta.modulos.reportes.dto.PuntoSerie;
import com.mediconecta.modulos.reportes.dto.ReporteResponse;
import com.mediconecta.modulos.reportes.repository.ReporteNegocioRepository;
import com.mediconecta.modulos.reportes.repository.ReporteNegocioRepository.AccionFila;
import com.mediconecta.modulos.reportes.repository.ReporteNegocioRepository.BloqueoFila;
import com.mediconecta.modulos.reportes.repository.ReporteNegocioRepository.StrikeFila;
import com.mediconecta.modulos.reportes.repository.ReporteNegocioRepository.TicketFila;
import com.mediconecta.modulos.strike.entity.EstadoStrike;
import com.mediconecta.modulos.tickets.entity.CategoriaTicket;

/** Reporte de soporte: cuantos problemas hay y que tan rapido se resuelven. */
@Service
@Transactional(readOnly = true)
public class ReporteSoporteService {

	private final ReporteNegocioRepository repositorio;

	public ReporteSoporteService(ReporteNegocioRepository repositorio) {
		this.repositorio = repositorio;
	}

	public ReporteResponse soporte(RangoFechas rango, boolean comparar, boolean incluirPrueba) {
		return Armado.armar(rango, comparar, r -> calcular(r, incluirPrueba));
	}

	Armado.Calculo calcular(RangoFechas rango, boolean incluirPrueba) {
		Instant desde = rango.desdeInstante();
		Instant hasta = rango.hastaInstante();

		List<TicketFila> vivos = repositorio.ticketsDelRango(desde, hasta, incluirPrueba);
		List<TicketFila> creados = vivos.stream().filter(t -> dentro(t.fechaCreacion(), desde, hasta)).toList();
		List<TicketFila> cerrados = vivos.stream().filter(t -> dentro(t.fechaCierre(), desde, hasta)).toList();
		// los tickets viejos no tienen fechaToma: quedan fuera de esta metrica en vez de contar como 0
		List<Double> hastaTomar = creados.stream().filter(t -> t.fechaToma() != null)
				.map(t -> minutos(t.fechaCreacion(), t.fechaToma())).toList();
		List<Double> hastaCerrar = cerrados.stream().map(t -> minutos(t.fechaCreacion(), t.fechaCierre())).toList();

		List<StrikeFila> strikes = repositorio.strikesEntre(desde, hasta, incluirPrueba);
		long anulados = strikes.stream().filter(s -> s.estado() == EstadoStrike.ANULADO).count();
		List<BloqueoFila> bloqueos = repositorio.bloqueosEntre(desde, hasta, incluirPrueba);
		List<BloqueoFila> bloqueadas = bloqueos.stream().filter(b -> dentro(b.fechaBloqueo(), desde, hasta)).toList();
		List<BloqueoFila> desbloqueadas = bloqueos.stream().filter(b -> dentro(b.fechaDesbloqueo(), desde, hasta)).toList();
		List<AccionFila> acciones = repositorio.accionesEntre(desde, hasta);

		Map<String, Double> valores = new LinkedHashMap<>();
		valores.put("ticketsCreados", (double) creados.size());
		valores.put("ticketsResueltos", (double) cerrados.size());
		valores.put("tiempoTomaPromedioMin", Estadistica.promedio(hastaTomar));
		valores.put("tiempoTomaP90Min", Estadistica.percentil(hastaTomar, 90));
		valores.put("tiempoResolucionPromedioMin", Estadistica.promedio(hastaCerrar));
		valores.put("tiempoResolucionP90Min", Estadistica.percentil(hastaCerrar, 90));
		valores.put("strikesGenerados", (double) strikes.size());
		valores.put("tasaAnulacionStrikesPct", porcentaje(anulados, strikes.size()));
		valores.put("bloqueos", (double) bloqueadas.size());
		valores.put("desbloqueos", (double) desbloqueadas.size());
		valores.put("accionesSoporte", (double) acciones.size());

		Map<String, List<PuntoSerie>> series = new LinkedHashMap<>();
		for (CategoriaTicket c : CategoriaTicket.values()) {
			series.put("tickets." + c.name(), contar(rango, creados.stream().filter(t -> t.categoria() == c).toList(),
					TicketFila::fechaCreacion));
		}
		series.put("pendientesPorDia", pendientesPorDia(rango, vivos));
		for (EstadoStrike e : EstadoStrike.values()) {
			series.put("strikes." + e.name(), contar(rango, strikes.stream().filter(s -> s.estado() == e).toList(),
					StrikeFila::fechaGeneracion));
		}
		series.put("bloqueos.BLOQUEADAS", contar(rango, bloqueadas, BloqueoFila::fechaBloqueo));
		series.put("bloqueos.DESBLOQUEADAS", contar(rango, desbloqueadas, BloqueoFila::fechaDesbloqueo));

		Map<String, List<FilaRanking>> rankings = new LinkedHashMap<>();
		rankings.put("ticketsPorCategoria", contarPor(creados, t -> t.categoria().name()));
		rankings.put("tomadosPorAdmin", porAdmin(vivos.stream().filter(t -> dentro(t.fechaToma(), desde, hasta)).toList()));
		rankings.put("resueltosPorAdmin", porAdmin(cerrados.stream().filter(t -> t.adminId() != null).toList()));
		rankings.put("accionesPorTipo", contarPor(acciones, a -> a.tipo().name()));
		rankings.put("accionesPorAdmin", contarPor(acciones, AccionFila::adminNombre));

		return new Armado.Calculo(valores, Set.of(), series, rankings);
	}

	private static double minutos(Instant desde, Instant hasta) {
		return Duration.between(desde, hasta).toMillis() / 60000.0;
	}

	/**
	 * Tickets abiertos o en chat al final de cada dia del rango (sin importar la agrupacion: un
	 * "pendiente al cierre" se mide por dia).
	 */
	private static List<PuntoSerie> pendientesPorDia(RangoFechas rango, List<TicketFila> vivos) {
		List<PuntoSerie> puntos = new ArrayList<>();
		for (LocalDate d = rango.desde(); !d.isAfter(rango.hasta()); d = d.plusDays(1)) {
			Instant finDelDia = d.plusDays(1).atStartOfDay(rango.zona()).toInstant();
			long pendientes = vivos.stream()
					.filter(t -> t.fechaCreacion().isBefore(finDelDia)
							&& (t.fechaCierre() == null || !t.fechaCierre().isBefore(finDelDia)))
					.count();
			puntos.add(new PuntoSerie(d.toString(), BigDecimal.valueOf(pendientes)));
		}
		return puntos;
	}

	private static List<FilaRanking> porAdmin(List<TicketFila> tickets) {
		Map<Long, String> nombres = new LinkedHashMap<>();
		Map<Long, Long> conteo = new LinkedHashMap<>();
		for (TicketFila t : tickets) {
			if (t.adminId() != null) {
				nombres.putIfAbsent(t.adminId(), t.adminNombre());
				conteo.merge(t.adminId(), 1L, Long::sum);
			}
		}
		return conteo.entrySet().stream()
				.sorted(Map.Entry.<Long, Long>comparingByValue().reversed())
				.map(e -> fila(e.getKey(), nombres.get(e.getKey()), e.getValue()))
				.toList();
	}

	private static <T> List<FilaRanking> contarPor(List<T> items, Function<T, String> clave) {
		return items.stream().collect(Collectors.groupingBy(clave, Collectors.counting())).entrySet().stream()
				.sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey(Comparator.naturalOrder())))
				.map(e -> fila(null, e.getKey(), e.getValue()))
				.toList();
	}
}
