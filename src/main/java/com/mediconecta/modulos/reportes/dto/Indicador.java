package com.mediconecta.modulos.reportes.dto;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Un valor con el del tramo anterior y su variacion.
 *
 * <p>{@code variacion} es una fraccion (0.125 = +12,5 %) y queda en {@code null} cuando el
 * anterior fue 0: si hoy hubo 5 y ayer 0, {@code nuevo} es true y el front muestra "nuevo" en
 * vez de un "infinito %".
 */
public record Indicador(BigDecimal valor, BigDecimal anterior, Double variacion, boolean nuevo) {

	public static Indicador de(BigDecimal valor, BigDecimal anterior) {
		if (anterior.signum() == 0) {
			return new Indicador(valor, anterior, null, valor.signum() != 0);
		}
		double variacion = valor.subtract(anterior).divide(anterior, 6, RoundingMode.HALF_UP).doubleValue();
		return new Indicador(valor, anterior, variacion, false);
	}

	/** Un valor sin periodo de comparacion: anterior y variacion quedan en null. */
	public static Indicador sinComparar(BigDecimal valor) {
		return new Indicador(valor, null, null, false);
	}

	/** Un valor que puede no existir (promedio sin datos): null se mantiene null, no se vuelve 0. */
	public static Indicador de(Double valor, Double anterior, boolean comparar) {
		BigDecimal v = redondear(valor);
		if (!comparar) {
			return sinComparar(v);
		}
		BigDecimal a = redondear(anterior);
		if (v == null || a == null) {
			return new Indicador(v, a, null, false);
		}
		return de(v, a);
	}

	private static BigDecimal redondear(Double d) {
		return d == null ? null : BigDecimal.valueOf(d).setScale(2, RoundingMode.HALF_UP);
	}

	public static Indicador de(long valor, long anterior) {
		return de(BigDecimal.valueOf(valor), BigDecimal.valueOf(anterior));
	}
}
