package com.mediconecta.modulos.reportes.service;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Pasa un instante al balde (hora, dia, semana o mes) al que pertenece, siempre en la zona de
 * los reportes. Las series se arman en Java y no en SQL porque {@code date_trunc ... at time
 * zone} es de PostgreSQL y el perfil h2 no lo soporta igual.
 *
 * <p>Las semanas arrancan el lunes (ISO). Una etiqueta de balde es texto ordenable:
 * {@code 2026-11-03T14:00}, {@code 2026-11-03}, {@code 2026-11-02} (lunes de la semana) o
 * {@code 2026-11}.
 */
public final class Agrupador {

	private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:00");

	private Agrupador() {
	}

	public static String baldeDe(Instant instante, ZoneId zona, Agrupacion agrupacion) {
		LocalDateTime local = LocalDateTime.ofInstant(instante, zona);
		return switch (agrupacion) {
			case HORA -> local.format(HORA);
			case DIA -> local.toLocalDate().toString();
			case SEMANA -> lunesDe(local.toLocalDate()).toString();
			case MES -> YearMonth.from(local).toString();
		};
	}

	/**
	 * Todos los baldes del rango, en orden y con los vacios incluidos: sin ellos un grafico une
	 * los puntos salteando dias y la linea miente.
	 */
	public static List<String> baldes(RangoFechas rango) {
		List<String> baldes = new ArrayList<>();
		switch (rango.agrupar()) {
			case HORA -> {
				LocalDateTime cursor = rango.desde().atStartOfDay();
				LocalDateTime fin = rango.hasta().plusDays(1).atStartOfDay();
				while (cursor.isBefore(fin)) {
					baldes.add(cursor.format(HORA));
					cursor = cursor.plusHours(1);
				}
			}
			case DIA -> {
				for (LocalDate d = rango.desde(); !d.isAfter(rango.hasta()); d = d.plusDays(1)) {
					baldes.add(d.toString());
				}
			}
			case SEMANA -> {
				for (LocalDate d = lunesDe(rango.desde()); !d.isAfter(rango.hasta()); d = d.plusWeeks(1)) {
					baldes.add(d.toString());
				}
			}
			case MES -> {
				YearMonth ultimo = YearMonth.from(rango.hasta());
				for (YearMonth m = YearMonth.from(rango.desde()); !m.isAfter(ultimo); m = m.plusMonths(1)) {
					baldes.add(m.toString());
				}
			}
		}
		return baldes;
	}

	private static LocalDate lunesDe(LocalDate fecha) {
		return fecha.with(DayOfWeek.MONDAY);
	}
}
