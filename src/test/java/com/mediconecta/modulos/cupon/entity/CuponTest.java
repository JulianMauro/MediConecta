package com.mediconecta.modulos.cupon.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.junit.jupiter.api.Test;

import com.mediconecta.modulos.membresia.entity.Membresia;
import com.mediconecta.modulos.membresia.entity.TipoMembresia;

class CuponTest {

	private Cupon cupon(TipoCupon tipo, String valor) {
		return new Cupon("verano 20", null, tipo, new BigDecimal(valor), null, null, null, null);
	}

	@Test
	void elCodigoSeNormalizaAMayusculasSinEspacios() {
		assertThat(cupon(TipoCupon.PORCENTAJE, "20").getCodigo()).isEqualTo("VERANO20");
		assertThat(Cupon.normalizar("  hola mundo ")).isEqualTo("HOLAMUNDO");
	}

	@Test
	void elPorcentajeDescuentaSobreElPrecio() {
		assertThat(cupon(TipoCupon.PORCENTAJE, "20").descuentoSobre(new BigDecimal("5000")))
				.isEqualByComparingTo("1000.00");
	}

	@Test
	void elMontoFijoNuncaDescuentaMasQueElPrecio() {
		assertThat(cupon(TipoCupon.MONTO_FIJO, "9000").descuentoSobre(new BigDecimal("5000")))
				.isEqualByComparingTo("5000");
	}

	@Test
	void unPlanPromocionalVencidoYaNoEstaDisponible() {
		Membresia plan = new Membresia("Promo", TipoMembresia.SEMANAL, 45, new BigDecimal("100"), BigDecimal.TEN, 5, 0);
		plan.configurarOferta("oferta", true, Instant.now().minus(1, ChronoUnit.HOURS));
		assertThat(plan.promoVencida()).isTrue();
		assertThat(plan.disponible()).isFalse();

		plan.configurarOferta("oferta", true, Instant.now().plus(1, ChronoUnit.HOURS));
		assertThat(plan.disponible()).isTrue();
	}
}
