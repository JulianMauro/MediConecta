package com.mediconecta.modulos.reportes.dto;

import java.util.List;
import java.util.Map;

/**
 * Lo que tienen en comun todos los reportes: sirve para exportar cualquiera de sus tablas a CSV
 * sin saber de que area es.
 */
public interface ReporteTabular {

	RangoDto rango();

	Map<String, Indicador> indicadores();

	Map<String, List<PuntoSerie>> series();

	Map<String, List<FilaRanking>> rankings();
}
