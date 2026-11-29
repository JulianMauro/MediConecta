package com.mediconecta.modulos.reportes.service;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mediconecta.modulos.pago.entity.ConceptoPago;
import com.mediconecta.modulos.reportes.dto.Alerta;
import com.mediconecta.modulos.reportes.dto.Alerta.Gravedad;
import com.mediconecta.modulos.reportes.dto.Indicador;
import com.mediconecta.modulos.reportes.dto.PuntoSerie;
import com.mediconecta.modulos.reportes.dto.ResumenResponse;
import com.mediconecta.modulos.reportes.dto.ResumenResponse.Ahora;
import com.mediconecta.modulos.reportes.dto.ResumenResponse.HoyVsAyer;
import com.mediconecta.modulos.reportes.dto.ResumenResponse.PagosPendientes;
import com.mediconecta.modulos.reportes.dto.ResumenResponse.Pendientes;
import com.mediconecta.modulos.reportes.repository.ReporteRepository;
import com.mediconecta.modulos.reportes.repository.ReporteRepository.ConteoConMasViejo;
import com.mediconecta.modulos.reportes.repository.ReporteRepository.OcupacionEstacion;

/** Arma la pantalla de inicio del panel: "ahora", hoy contra ayer, alertas y el grafico de las ultimas 24 h. */
@Service
@Transactional(readOnly = true)
public class ResumenService {

	private final ReporteRepository repositorio;
	private final ReportesConfig config;

	public ResumenService(ReporteRepository repositorio, ReportesConfig config) {
		this.repositorio = repositorio;
		this.config = config;
	}

	public ResumenResponse resumen() {
		return resumen(Instant.now());
	}

	/** El instante se recibe para poder probar los tramos de "hoy" y "ayer" sin depender del reloj. */
	ResumenResponse resumen(Instant ahora) {
		ZoneId zona = config.zona();
		return new ResumenResponse(
				ahora,
				zona.getId(),
				ahora(ahora),
				hoyVsAyer(ahora, zona),
				alertas(ahora),
				usuariosEnViaje24h(ahora, zona));
	}

	private Ahora ahora(Instant ahora) {
		Map<String, Long> bicicletas = new LinkedHashMap<>();
		repositorio.bicicletasPorEstado().forEach((estado, n) -> bicicletas.put(estado.name(), n));
		Map<String, Long> docks = new LinkedHashMap<>();
		repositorio.docksPorEstado().forEach((estado, n) -> docks.put(estado.name(), n));

		ConteoConMasViejo tickets = repositorio.ticketsAbiertos();
		ReporteRepository.PagosPendientes pagos = repositorio.pagosPendientes();

		return new Ahora(
				repositorio.viajesEnCurso(),
				bicicletas,
				docks,
				repositorio.suscripcionesVigentes(ahora),
				new Pendientes(tickets.cantidad(), minutosDesde(tickets.masViejo(), ahora)),
				new PagosPendientes(pagos.cantidad(), pagos.monto(), minutosDesde(pagos.masViejo(), ahora)),
				repositorio.cuentasBloqueadas());
	}

	/**
	 * Hoy desde las 00:00 hasta ahora, contra ayer desde las 00:00 hasta esta misma hora. Comparar
	 * contra el dia completo de ayer haria que a las 10 de la manana todo parezca en baja.
	 */
	private HoyVsAyer hoyVsAyer(Instant ahora, ZoneId zona) {
		ZonedDateTime local = ahora.atZone(zona);
		Instant inicioHoy = local.toLocalDate().atStartOfDay(zona).toInstant();
		Instant inicioAyer = local.toLocalDate().minusDays(1).atStartOfDay(zona).toInstant();
		Instant mismaHoraAyer = local.minusDays(1).toInstant();

		BigDecimal membresiasHoy = repositorio.recaudacion(ConceptoPago.MEMBRESIA, inicioHoy, ahora);
		BigDecimal membresiasAyer = repositorio.recaudacion(ConceptoPago.MEMBRESIA, inicioAyer, mismaHoraAyer);
		BigDecimal extraHoy = repositorio.recaudacion(ConceptoPago.TIEMPO_EXTRA, inicioHoy, ahora);
		BigDecimal extraAyer = repositorio.recaudacion(ConceptoPago.TIEMPO_EXTRA, inicioAyer, mismaHoraAyer);

		return new HoyVsAyer(
				Indicador.de(repositorio.viajesIniciados(inicioHoy, ahora),
						repositorio.viajesIniciados(inicioAyer, mismaHoraAyer)),
				Indicador.de(membresiasHoy.add(extraHoy), membresiasAyer.add(extraAyer)),
				Indicador.de(membresiasHoy, membresiasAyer),
				Indicador.de(extraHoy, extraAyer),
				Indicador.de(repositorio.usuariosNuevos(inicioHoy, ahora),
						repositorio.usuariosNuevos(inicioAyer, mismaHoraAyer)),
				Indicador.de(repositorio.suscripcionesNuevas(inicioHoy, ahora),
						repositorio.suscripcionesNuevas(inicioAyer, mismaHoraAyer)),
				Indicador.de(repositorio.ticketsCreados(inicioHoy, ahora),
						repositorio.ticketsCreados(inicioAyer, mismaHoraAyer)));
	}

	private List<Alerta> alertas(Instant ahora) {
		List<Alerta> alertas = new ArrayList<>();

		ConteoConMasViejo viajes = repositorio.viajesAbiertosAntesDe(ahora.minus(config.viajeAbierto()));
		if (viajes.cantidad() > 0) {
			alertas.add(new Alerta("VIAJE_ABIERTO", Gravedad.ALTA,
					plural(viajes.cantidad(), "viaje abierto", "viajes abiertos") + " hace mucho",
					"El mas viejo empezo hace " + duracion(minutosDesde(viajes.masViejo(), ahora))
							+ " (umbral: " + horas(config.viajeAbierto()) + "). Puede ser una bici que no se devolvio.",
					"/tickets"));
		}

		long inconsistentes = repositorio.bicicletasInconsistentes();
		if (inconsistentes > 0) {
			alertas.add(new Alerta("BICI_INCONSISTENTE", Gravedad.ALTA,
					plural(inconsistentes, "bicicleta inconsistente", "bicicletas inconsistentes"),
					"En viaje sin un viaje abierto, o disponible sin estar en un anclaje ni en un almacen.",
					"/admin/flota"));
		}

		ConteoConMasViejo tickets = repositorio.ticketsAbiertosAntesDe(ahora.minus(config.ticketSinTomar()));
		if (tickets.cantidad() > 0) {
			alertas.add(new Alerta("TICKET_SIN_TOMAR", Gravedad.MEDIA,
					plural(tickets.cantidad(), "ticket sin tomar", "tickets sin tomar"),
					"El mas viejo espera hace " + duracion(minutosDesde(tickets.masViejo(), ahora))
							+ " (umbral: " + config.ticketSinTomar().toMinutes() + " min).",
					"/tickets"));
		}

		alertasDeEstaciones(alertas);

		ConteoConMasViejo pagos = repositorio.pagosPendientesAntesDe(ahora.minus(config.pagoPendiente()));
		if (pagos.cantidad() > 0) {
			alertas.add(new Alerta("PAGO_PENDIENTE_VIEJO", Gravedad.MEDIA,
					plural(pagos.cantidad(), "pago pendiente viejo", "pagos pendientes viejos"),
					"El mas viejo se creo hace " + duracion(minutosDesde(pagos.masViejo(), ahora))
							+ " (umbral: " + horas(config.pagoPendiente()) + ").",
					null));
		}

		long porVencer = repositorio.suscripcionesPorVencer(ahora,
				ahora.plus(Duration.ofDays(config.suscripcionPorVencerDias())));
		if (porVencer > 0) {
			alertas.add(new Alerta("SUSCRIPCION_POR_VENCER", Gravedad.BAJA,
					plural(porVencer, "suscripcion por vencer", "suscripciones por vencer"),
					"Vencen en los proximos " + config.suscripcionPorVencerDias() + " dias.", null));
		}

		// sorted es estable: dentro de una gravedad queda el orden en que se armaron
		return alertas.stream().sorted(Comparator.comparing(Alerta::gravedad)).toList();
	}

	private void alertasDeEstaciones(List<Alerta> alertas) {
		List<String> vacias = new ArrayList<>();
		List<String> llenas = new ArrayList<>();
		List<String> conDocksRotos = new ArrayList<>();
		long docksFuera = 0;

		for (OcupacionEstacion e : repositorio.ocupacionPorEstacion()) {
			if (e.ocupados() == 0) {
				vacias.add(e.nombre());
			} else if (e.libres() == 0) {
				llenas.add(e.nombre());
			}
			if (e.fueraServicio() > 0) {
				conDocksRotos.add(e.nombre() + " (" + e.fueraServicio() + ")");
				docksFuera += e.fueraServicio();
			}
		}

		if (!vacias.isEmpty()) {
			alertas.add(new Alerta("ESTACION_VACIA", Gravedad.MEDIA,
					plural(vacias.size(), "estacion vacia", "estaciones vacias"),
					"Sin ninguna bici: " + String.join(", ", vacias) + ".", "/admin/estaciones"));
		}
		if (!llenas.isEmpty()) {
			alertas.add(new Alerta("ESTACION_LLENA", Gravedad.MEDIA,
					plural(llenas.size(), "estacion llena", "estaciones llenas"),
					"Sin un dock libre para devolver: " + String.join(", ", llenas) + ".", "/admin/estaciones"));
		}
		if (docksFuera > 0) {
			alertas.add(new Alerta("DOCKS_FUERA_SERVICIO", Gravedad.BAJA,
					plural(docksFuera, "dock fuera de servicio", "docks fuera de servicio"),
					"Por estacion: " + String.join(", ", conDocksRotos) + ".", "/admin/estaciones"));
		}
	}

	private List<PuntoSerie> usuariosEnViaje24h(Instant ahora, ZoneId zona) {
		return repositorio.usuariosEnViajeDesde(ahora.minus(Duration.ofHours(24))).stream()
				.map(f -> new PuntoSerie(Agrupador.baldeDe((Instant) f[0], zona, Agrupacion.HORA),
						BigDecimal.valueOf(((Number) f[1]).longValue())))
				.toList();
	}

	private static Long minutosDesde(Instant desde, Instant ahora) {
		return desde == null ? null : Math.max(0, Duration.between(desde, ahora).toMinutes());
	}

	private static String plural(long n, String singular, String plural) {
		return n + " " + (n == 1 ? singular : plural);
	}

	private static String duracion(Long minutos) {
		if (minutos == null) {
			return "?";
		}
		if (minutos < 60) {
			return minutos + " min";
		}
		long horas = minutos / 60;
		if (horas < 48) {
			return horas + " h " + (minutos % 60) + " min";
		}
		return (horas / 24) + " dias";
	}

	private static String horas(Duration d) {
		return d.toHours() + " h";
	}
}
