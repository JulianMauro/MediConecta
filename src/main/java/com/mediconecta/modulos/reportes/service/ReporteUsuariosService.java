package com.mediconecta.modulos.reportes.service;

import static com.mediconecta.modulos.reportes.service.Armado.contar;
import static com.mediconecta.modulos.reportes.service.Armado.fila;
import static com.mediconecta.modulos.reportes.service.Armado.porcentaje;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mediconecta.modulos.reportes.dto.FilaRanking;
import com.mediconecta.modulos.reportes.dto.PuntoSerie;
import com.mediconecta.modulos.reportes.dto.ReporteResponse;
import com.mediconecta.modulos.reportes.dto.ViajeFila;
import com.mediconecta.modulos.reportes.repository.ReporteNegocioRepository;
import com.mediconecta.modulos.reportes.repository.ReporteNegocioRepository.UsuarioFila;
import com.mediconecta.modulos.reportes.repository.ReporteRepository;

/** Reporte de usuarios: cuantos hay, cuantos usan el sistema y cuantos pagan. */
@Service
@Transactional(readOnly = true)
public class ReporteUsuariosService {

	private static final int TOP = 10;

	private final ReporteRepository repositorio;
	private final ReporteNegocioRepository negocio;

	public ReporteUsuariosService(ReporteRepository repositorio, ReporteNegocioRepository negocio) {
		this.repositorio = repositorio;
		this.negocio = negocio;
	}

	public ReporteResponse usuarios(RangoFechas rango, boolean comparar, boolean incluirPrueba) {
		Instant ahora = Instant.now();
		return Armado.armar(rango, comparar, r -> calcular(r, ahora, incluirPrueba));
	}

	Armado.Calculo calcular(RangoFechas rango, Instant ahora, boolean incluirPrueba) {
		Instant desde = rango.desdeInstante();
		Instant hasta = rango.hastaInstante();

		List<Instant> registros = negocio.fechasDeRegistro(desde, hasta, incluirPrueba);
		List<ViajeFila> viajes = repositorio.viajesEntre(desde, hasta, incluirPrueba);
		Map<Long, Long> viajesPorUsuario = viajes.stream()
				.collect(Collectors.groupingBy(ViajeFila::usuarioId, Collectors.counting()));
		long clientes = negocio.clientesActivos(incluirPrueba);
		long conPlan = negocio.usuariosVigentes(ahora, incluirPrueba);

		Map<String, Double> valores = new LinkedHashMap<>();
		valores.put("registros", (double) registros.size());
		valores.put("usuariosActivos", (double) viajesPorUsuario.size());
		valores.put("viajesPorUsuarioActivo", viajesPorUsuario.isEmpty() ? null
				: (double) viajes.size() / viajesPorUsuario.size());
		valores.put("clientesActivos", (double) clientes);
		valores.put("conPlanVigentePct", porcentaje(conPlan, clientes));

		Map<String, List<PuntoSerie>> series = new LinkedHashMap<>();
		series.put("registros", contar(rango, registros, i -> i));
		series.put("usuariosActivos", activosPorPeriodo(rango, viajes));

		Map<String, List<FilaRanking>> rankings = new LinkedHashMap<>();
		rankings.put("recurrencia", recurrencia(viajesPorUsuario));
		rankings.put("topUsuarios", topUsuarios(viajesPorUsuario));
		rankings.put("usuariosConStrikes", negocio.usuariosConStrikesActivos(incluirPrueba).stream()
				.map(c -> fila(c.id(), c.etiqueta(), c.cantidad())).toList());
		rankings.put("usuariosPorRol", negocio.usuariosPorRol(incluirPrueba).stream()
				.map(c -> fila(null, c.etiqueta(), c.cantidad())).toList());

		return new Armado.Calculo(valores, Set.of("clientesActivos", "conPlanVigentePct"), series, rankings);
	}

	/** Usuarios distintos con al menos un viaje, por balde. */
	private static List<PuntoSerie> activosPorPeriodo(RangoFechas rango, List<ViajeFila> viajes) {
		Map<String, Set<Long>> porBalde = new LinkedHashMap<>();
		Agrupador.baldes(rango).forEach(b -> porBalde.put(b, new LinkedHashSet<>()));
		for (ViajeFila v : viajes) {
			porBalde.get(Agrupador.baldeDe(v.fechaInicio(), rango.zona(), rango.agrupar())).add(v.usuarioId());
		}
		return porBalde.entrySet().stream()
				.map(e -> new PuntoSerie(e.getKey(), BigDecimal.valueOf(e.getValue().size())))
				.toList();
	}

	/** Cuantos usuarios activos hicieron 1, 2 a 5, 6 a 20 o mas de 20 viajes. */
	private static List<FilaRanking> recurrencia(Map<Long, Long> viajesPorUsuario) {
		long[] baldes = new long[4];
		for (long n : viajesPorUsuario.values()) {
			baldes[n == 1 ? 0 : n <= 5 ? 1 : n <= 20 ? 2 : 3]++;
		}
		return List.of(fila(null, "1 viaje", baldes[0]), fila(null, "2 a 5 viajes", baldes[1]),
				fila(null, "6 a 20 viajes", baldes[2]), fila(null, "Más de 20 viajes", baldes[3]));
	}

	private List<FilaRanking> topUsuarios(Map<Long, Long> viajesPorUsuario) {
		List<Map.Entry<Long, Long>> top = viajesPorUsuario.entrySet().stream()
				.sorted(Map.Entry.<Long, Long>comparingByValue().reversed())
				.limit(TOP)
				.toList();
		Map<Long, UsuarioFila> datos = negocio.usuariosPorIds(top.stream().map(Map.Entry::getKey).toList()).stream()
				.collect(Collectors.toMap(UsuarioFila::id, u -> u));
		return top.stream()
				.map(e -> {
					UsuarioFila u = datos.get(e.getKey());
					return fila(e.getKey(), u.nombre() + " " + u.apellido() + " <" + u.email() + ">", e.getValue());
				})
				.toList();
	}
}
