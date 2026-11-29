package com.mediconecta.modulos.reportes.service;

/** Tamano del balde en que se agrupan las series de un reporte. */
public enum Agrupacion {

	HORA,
	DIA,
	SEMANA,
	MES;

	/** La agrupacion que mejor se lee para un rango de esa cantidad de dias. */
	public static Agrupacion sugeridaPara(long dias) {
		if (dias <= 2) {
			return HORA;
		}
		if (dias <= 62) {
			return DIA;
		}
		if (dias <= 180) {
			return SEMANA;
		}
		return MES;
	}
}
