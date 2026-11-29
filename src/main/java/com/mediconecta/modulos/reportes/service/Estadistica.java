package com.mediconecta.modulos.reportes.service;

import java.util.Collection;
import java.util.List;

/** Promedio y percentiles de una lista de valores. Con la lista vacia devuelven null, no 0: "sin datos" no es "cero". */
public final class Estadistica {

	private Estadistica() {
	}

	public static Double promedio(Collection<? extends Number> valores) {
		if (valores.isEmpty()) {
			return null;
		}
		return valores.stream().mapToDouble(Number::doubleValue).average().orElse(0);
	}

	/**
	 * Percentil por rango mas cercano (nearest-rank): el valor de la posicion ceil(p/100 * n) de la
	 * lista ordenada. Con 1 valor es ese valor para cualquier p; con 2 valores la mediana es el menor.
	 */
	public static Double percentil(Collection<? extends Number> valores, double p) {
		if (valores.isEmpty()) {
			return null;
		}
		List<Double> ordenados = valores.stream().map(Number::doubleValue).sorted().toList();
		int posicion = (int) Math.ceil(p / 100.0 * ordenados.size());
		return ordenados.get(Math.max(1, Math.min(ordenados.size(), posicion)) - 1);
	}

	public static Double mediana(Collection<? extends Number> valores) {
		return percentil(valores, 50);
	}
}
