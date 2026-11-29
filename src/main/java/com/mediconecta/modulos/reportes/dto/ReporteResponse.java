package com.mediconecta.modulos.reportes.dto;

import java.util.List;
import java.util.Map;

/**
 * Respuesta de los reportes comercial, de soporte, de flota y de usuarios. Las series que se
 * dibujan apiladas comparten un prefijo ("tickets.ANCLAJE", "tickets.PAGO"): el front las junta.
 */
public record ReporteResponse(
		RangoDto rango,
		Map<String, Indicador> indicadores,
		Map<String, List<PuntoSerie>> series,
		Map<String, List<FilaRanking>> rankings) implements ReporteTabular {
}
