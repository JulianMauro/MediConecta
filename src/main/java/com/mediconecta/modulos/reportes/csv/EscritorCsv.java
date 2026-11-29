package com.mediconecta.modulos.reportes.csv;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;

/**
 * CSV que Excel en espanol abre bien: UTF-8 con BOM (si no, las tildes salen rotas), separador
 * punto y coma (la coma es el separador decimal) y coma como decimal en los numeros.
 */
public final class EscritorCsv {

	private static final byte[] BOM = { (byte) 0xEF, (byte) 0xBB, (byte) 0xBF };

	private EscritorCsv() {
	}

	public static byte[] escribir(List<String> encabezado, List<List<String>> filas) {
		StringBuilder sb = new StringBuilder();
		sb.append(linea(encabezado));
		filas.forEach(f -> sb.append(linea(f)));
		byte[] cuerpo = sb.toString().getBytes(StandardCharsets.UTF_8);
		byte[] todo = new byte[BOM.length + cuerpo.length];
		System.arraycopy(BOM, 0, todo, 0, BOM.length);
		System.arraycopy(cuerpo, 0, todo, BOM.length, cuerpo.length);
		return todo;
	}

	private static String linea(List<String> celdas) {
		return celdas.stream().map(EscritorCsv::celda).collect(Collectors.joining(";")) + "\r\n";
	}

	/**
	 * Escapa comillas, separadores y saltos de linea, y neutraliza las celdas de texto que Excel
	 * leeria como formula (= + - @): los nombres de usuarios y estaciones los escribe cualquiera.
	 */
	static String celda(String valor) {
		if (valor == null) {
			return "";
		}
		String v = valor;
		if (!v.isEmpty() && "=+-@\t\r".indexOf(v.charAt(0)) >= 0 && !esNumero(v)) {
			v = "'" + v;
		}
		if (v.contains(";") || v.contains("\"") || v.contains("\n") || v.contains("\r")) {
			v = "\"" + v.replace("\"", "\"\"") + "\"";
		}
		return v;
	}

	private static boolean esNumero(String v) {
		return v.matches("-?\\d+(,\\d+)?");
	}

	/** Numero con coma decimal y sin notacion cientifica; null queda vacio. */
	public static String numero(BigDecimal n) {
		return n == null ? "" : n.stripTrailingZeros().toPlainString().replace('.', ',');
	}
}
