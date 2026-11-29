package com.mediconecta.modulos.reportes.service;

import java.time.Duration;
import java.time.ZoneId;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Zona horaria, tope de rango y umbrales de las alertas, leidos de {@code app.reportes.*}.
 *
 * <p>La zona es fija a proposito: en el contenedor {@code ZoneId.systemDefault()} es UTC, y
 * un viaje de las 22 h caeria en el dia siguiente.
 */
@Component
public class ReportesConfig {

	private final ZoneId zona;
	private final int maxDias;
	private final Duration viajeAbierto;
	private final Duration ticketSinTomar;
	private final Duration pagoPendiente;
	private final int suscripcionPorVencerDias;

	public ReportesConfig(
			@Value("${app.reportes.zona:America/Argentina/Buenos_Aires}") String zona,
			@Value("${app.reportes.max-dias:366}") int maxDias,
			@Value("${app.reportes.alerta.viaje-abierto-horas:3}") long viajeAbiertoHoras,
			@Value("${app.reportes.alerta.ticket-sin-tomar-minutos:15}") long ticketSinTomarMinutos,
			@Value("${app.reportes.alerta.pago-pendiente-horas:24}") long pagoPendienteHoras,
			@Value("${app.reportes.alerta.suscripcion-por-vencer-dias:3}") int suscripcionPorVencerDias) {
		this.zona = ZoneId.of(zona);
		this.maxDias = maxDias;
		this.viajeAbierto = Duration.ofHours(viajeAbiertoHoras);
		this.ticketSinTomar = Duration.ofMinutes(ticketSinTomarMinutos);
		this.pagoPendiente = Duration.ofHours(pagoPendienteHoras);
		this.suscripcionPorVencerDias = suscripcionPorVencerDias;
	}

	public ZoneId zona() {
		return zona;
	}

	public int maxDias() {
		return maxDias;
	}

	public Duration viajeAbierto() {
		return viajeAbierto;
	}

	public Duration ticketSinTomar() {
		return ticketSinTomar;
	}

	public Duration pagoPendiente() {
		return pagoPendiente;
	}

	public int suscripcionPorVencerDias() {
		return suscripcionPorVencerDias;
	}
}
