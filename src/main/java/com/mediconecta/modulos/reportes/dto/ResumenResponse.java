package com.mediconecta.modulos.reportes.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Pantalla de inicio del panel: como esta el sistema ahora y que necesita atencion. */
public record ResumenResponse(
		Instant generadoEn,
		String zona,
		Ahora ahora,
		HoyVsAyer hoyVsAyer,
		List<Alerta> alertas,
		List<PuntoSerie> usuariosEnViaje24h) {

	/** Cantidad de elementos pendientes y hace cuantos minutos espera el mas viejo (null si no hay). */
	public record Pendientes(long cantidad, Long minutosMasViejo) {
	}

	public record PagosPendientes(long cantidad, BigDecimal monto, Long minutosMasViejo) {
	}

	public record Ahora(
			long viajesEnCurso,
			Map<String, Long> bicicletas,
			Map<String, Long> docks,
			long suscripcionesVigentes,
			Pendientes ticketsEsperando,
			PagosPendientes pagosPendientes,
			long cuentasBloqueadas) {
	}

	/** Cada valor contra el mismo tramo horario de ayer (comparar con el dia completo mentiria a la manana). */
	public record HoyVsAyer(
			Indicador viajes,
			Indicador recaudacion,
			Indicador recaudacionMembresias,
			Indicador recaudacionTiempoExtra,
			Indicador usuariosNuevos,
			Indicador suscripcionesNuevas,
			Indicador ticketsCreados) {
	}
}
