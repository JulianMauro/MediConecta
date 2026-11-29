package com.mediconecta.modulos.reportes.dto;

import java.util.List;
import java.util.Map;

/**
 * Reporte de operacion: cuanto y como se usan las bicis. Las series traen todos los baldes del
 * rango (con 0 donde no hubo viajes). {@code mapaCalor[dia][hora]}: dia 0 = lunes.
 */
public record OperacionResponse(
		RangoDto rango,
		Map<String, Indicador> indicadores,
		Map<String, List<PuntoSerie>> series,
		Map<String, List<FilaRanking>> rankings,
		int[][] mapaCalor) implements ReporteTabular {
}
