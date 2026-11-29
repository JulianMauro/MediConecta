package com.mediconecta.modulos.reportes.csv;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;

class EscritorCsvTest {

	@Test
	void empiezaConBomUtf8ParaQueExcelEntiendaLasTildes() {
		byte[] csv = EscritorCsv.escribir(List.of("etiqueta", "valor"), List.of(List.of("Estación", "1")));
		assertThat(csv[0]).isEqualTo((byte) 0xEF);
		assertThat(csv[1]).isEqualTo((byte) 0xBB);
		assertThat(csv[2]).isEqualTo((byte) 0xBF);
		assertThat(new String(csv, 3, csv.length - 3, StandardCharsets.UTF_8)).isEqualTo("etiqueta;valor\r\nEstación;1\r\n");
	}

	@Test
	void losNumerosLlevanComaDecimalYSinNotacionCientifica() {
		assertThat(EscritorCsv.numero(new BigDecimal("1234.50"))).isEqualTo("1234,5");
		assertThat(EscritorCsv.numero(new BigDecimal("1E+3"))).isEqualTo("1000");
		assertThat(EscritorCsv.numero(null)).isEmpty();
	}

	@Test
	void escapaSeparadoresComillasYSaltosDeLinea() {
		assertThat(EscritorCsv.celda("a;b")).isEqualTo("\"a;b\"");
		assertThat(EscritorCsv.celda("dice \"hola\"")).isEqualTo("\"dice \"\"hola\"\"\"");
		assertThat(EscritorCsv.celda("linea1\nlinea2")).isEqualTo("\"linea1\nlinea2\"");
	}

	@Test
	void neutralizaLasFormulasPeroNoLosNumerosNegativos() {
		assertThat(EscritorCsv.celda("=CMD()")).isEqualTo("'=CMD()");
		assertThat(EscritorCsv.celda("@SUM(A1)")).isEqualTo("'@SUM(A1)");
		assertThat(EscritorCsv.celda("-2")).isEqualTo("-2");
		assertThat(EscritorCsv.celda("-2,5")).isEqualTo("-2,5");
	}
}
