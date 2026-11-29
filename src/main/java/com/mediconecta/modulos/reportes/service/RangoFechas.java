package com.mediconecta.modulos.reportes.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Rango pedido por el admin: fechas locales, con {@code hasta} inclusivo (llega hasta las
 * 23:59:59 de ese dia). Se valida aca para que un pedido malo sea un 400 con mensaje y no
 * un 500, y para que "todo" no traiga la base entera.
 */
public record RangoFechas(LocalDate desde, LocalDate hasta, ZoneId zona, Agrupacion agrupar) {

	public static RangoFechas de(String desde, String hasta, String agrupar, ZoneId zona, int maxDias) {
		LocalDate d = fecha("desde", desde);
		LocalDate h = fecha("hasta", hasta);
		if (d.isAfter(h)) {
			throw invalido("'desde' no puede ser posterior a 'hasta'");
		}
		long dias = ChronoUnit.DAYS.between(d, h) + 1;
		if (dias > maxDias) {
			throw invalido("el rango es de " + dias + " dias y el maximo es " + maxDias);
		}
		return new RangoFechas(d, h, zona, agrupacion(agrupar, dias));
	}

	private static LocalDate fecha(String nombre, String valor) {
		if (valor == null || valor.isBlank()) {
			throw invalido("falta '" + nombre + "' (formato AAAA-MM-DD)");
		}
		try {
			return LocalDate.parse(valor.trim());
		} catch (DateTimeParseException e) {
			throw invalido("'" + nombre + "' no es una fecha valida (formato AAAA-MM-DD)");
		}
	}

	private static Agrupacion agrupacion(String valor, long dias) {
		if (valor == null || valor.isBlank()) {
			return Agrupacion.sugeridaPara(dias);
		}
		try {
			return Agrupacion.valueOf(valor.trim().toUpperCase());
		} catch (IllegalArgumentException e) {
			throw invalido("'agrupar' tiene que ser HORA, DIA, SEMANA o MES");
		}
	}

	private static ResponseStatusException invalido(String mensaje) {
		return new ResponseStatusException(HttpStatus.BAD_REQUEST, mensaje);
	}

	public long dias() {
		return ChronoUnit.DAYS.between(desde, hasta) + 1;
	}

	/** Primer instante del rango (inclusive). */
	public Instant desdeInstante() {
		return desde.atStartOfDay(zona).toInstant();
	}

	/** Primer instante despues del rango (exclusivo): el comienzo del dia siguiente a {@code hasta}. */
	public Instant hastaInstante() {
		return hasta.plusDays(1).atStartOfDay(zona).toInstant();
	}

	/** El rango de la misma cantidad de dias que termina justo antes de este, para comparar. */
	public RangoFechas anterior() {
		long n = dias();
		return new RangoFechas(desde.minusDays(n), desde.minusDays(1), zona, agrupar);
	}
}
