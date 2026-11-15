package com.mediconecta.modulos.membresia.service;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mediconecta.modulos.auditoria.service.AuditoriaService;
import com.mediconecta.modulos.membresia.entity.EstadoSuscripcion;
import com.mediconecta.modulos.membresia.entity.SuscripcionUsuario;
import com.mediconecta.modulos.membresia.repository.SuscripcionUsuarioRepository;
import com.mediconecta.modulos.notificacion.entity.TipoNotificacion;
import com.mediconecta.modulos.notificacion.service.NotificacionService;

/**
 * Hace lo que hasta ahora no hacia nadie: pasar a VENCIDA las suscripciones que llegaron a su
 * fecha de fin, y avisarle al usuario antes ("tu plan vence en 3 dias") y despues ("tu plan vencio").
 *
 * Corre cada hora y se puede disparar a mano desde el panel. Es idempotente: una suscripcion
 * vencida ya no es ACTIVA, y el aviso previo sale una sola vez (aviso_vencimiento_enviado).
 * Los chequeos de "plan vigente" no dependen de este job (miran tambien la fecha de fin), asi que
 * si no corre un rato no se le regala tiempo a nadie: solo se atrasan el estado y los avisos.
 */
@Service
public class VencimientoSuscripcionService {

	private static final Logger log = LoggerFactory.getLogger(VencimientoSuscripcionService.class);
	private static final ZoneId ZONA = ZoneId.of("America/Argentina/Buenos_Aires");
	private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM");

	private final SuscripcionUsuarioRepository repository;
	private final NotificacionService notificacionService;
	private final AuditoriaService auditoriaService;
	private final int diasDeAviso;

	private final AtomicReference<Resultado> ultimo = new AtomicReference<>();

	public VencimientoSuscripcionService(SuscripcionUsuarioRepository repository,
			NotificacionService notificacionService, AuditoriaService auditoriaService,
			@Value("${app.reportes.alerta.suscripcion-por-vencer-dias:3}") int diasDeAviso) {
		this.repository = repository;
		this.notificacionService = notificacionService;
		this.auditoriaService = auditoriaService;
		this.diasDeAviso = diasDeAviso;
	}

	/** Resultado de una pasada, para mostrarlo en el panel. */
	public record Resultado(Instant ejecutadaEn, int vencidas, int avisosPrevios) {
	}

	/** Cada hora, y una vez al minuto de arrancar la app (por si estuvo apagada y se acumularon vencimientos). */
	@Scheduled(initialDelay = 60_000, fixedDelay = 3_600_000)
	public void programado() {
		try {
			Resultado r = procesar();
			if (r.vencidas() > 0 || r.avisosPrevios() > 0) {
				log.info("vencimientos: {} suscripciones vencidas, {} avisos previos", r.vencidas(), r.avisosPrevios());
			}
		} catch (RuntimeException e) {
			log.error("fallo el job de vencimientos de suscripciones", e);
		}
	}

	@Transactional
	public Resultado procesar() {
		Instant ahora = Instant.now();

		List<SuscripcionUsuario> vencidas = repository.vencidasAl(ahora);
		for (SuscripcionUsuario s : vencidas) {
			s.vencer();
			boolean tieneSiguiente = tieneOtroPlanVigente(s, ahora);
			notificacionService.crear(s.getUsuario(), null, TipoNotificacion.PLAN_VENCIDO,
					tieneSiguiente
							? "Terminó tu plan " + s.getMembresia().getNombre() + ". Ya sigue el próximo."
							: "Venció tu plan " + s.getMembresia().getNombre() + ". Para seguir sacando bicis, contratá uno desde Planes.");
		}

		Instant limite = ahora.plus(Duration.ofDays(diasDeAviso));
		int avisos = 0;
		for (SuscripcionUsuario s : repository.porVencerSinAviso(ahora, limite)) {
			s.marcarAvisoVencimientoEnviado();
			// Si ya tiene otro plan que arranca cuando termina este, no hay nada que avisar.
			if (tieneOtroPlanVigente(s, ahora)) {
				continue;
			}
			long dias = Math.max(ChronoUnit.DAYS.between(ahora, s.getFechaFin()), 0);
			String cuando = dias == 0 ? "hoy" : dias == 1 ? "en 1 día" : "en " + dias + " días";
			notificacionService.crear(s.getUsuario(), null, TipoNotificacion.PLAN_POR_VENCER,
					"Tu plan " + s.getMembresia().getNombre() + " vence " + cuando + " ("
							+ DIA.format(s.getFechaFin().atZone(ZONA)) + "). Renovalo desde Planes para no quedarte sin bici.");
			avisos++;
		}

		if (!vencidas.isEmpty()) {
			auditoriaService.registrarSistema("VENCER_SUSCRIPCIONES", "SUSCRIPCION", null,
					vencidas.size() + " suscripciones pasaron a VENCIDA");
		}
		Resultado resultado = new Resultado(ahora, vencidas.size(), avisos);
		ultimo.set(resultado);
		return resultado;
	}

	public Resultado ultimaEjecucion() {
		return ultimo.get();
	}

	/** Otro plan del mismo usuario que ya esta ACTIVO y arranca cuando termina este (o antes). */
	private boolean tieneOtroPlanVigente(SuscripcionUsuario actual, Instant ahora) {
		return repository.findByUsuarioId(actual.getUsuario().getId()).stream()
				.anyMatch(o -> !o.getId().equals(actual.getId())
						&& o.getEstado() == EstadoSuscripcion.ACTIVA
						&& o.getFechaFin() != null && o.getFechaFin().isAfter(ahora)
						&& !o.getFechaInicio().isAfter(actual.getFechaFin()));
	}
}
