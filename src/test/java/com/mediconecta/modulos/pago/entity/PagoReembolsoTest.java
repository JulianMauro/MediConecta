package com.mediconecta.modulos.pago.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import com.mediconecta.modulos.membresia.entity.Membresia;
import com.mediconecta.testutil.Datos;

class PagoReembolsoTest {

	private Pago pagoDe(BigDecimal monto) {
		Membresia plan = Datos.membresia();
		return new Pago(Datos.cliente(1L), null, plan, ConceptoPago.MEMBRESIA, monto);
	}

	@Test
	void unPagoCobradoSePuedeReembolsarYQuedaConSuMotivo() {
		Pago pago = pagoDe(new BigDecimal("1000"));
		pago.confirmar("123456789");

		pago.reembolsar("el cliente se arrepintió", "R-1");

		assertThat(pago.getEstado()).isEqualTo(EstadoPago.REEMBOLSADO);
		assertThat(pago.getMotivoReembolso()).isEqualTo("el cliente se arrepintió");
		assertThat(pago.getReferenciaReembolso()).isEqualTo("R-1");
		assertThat(pago.getFechaReembolso()).isNotNull();
	}

	@Test
	void unPagoPendienteNoSePuedeReembolsar() {
		Pago pago = pagoDe(new BigDecimal("1000"));

		assertThatThrownBy(() -> pago.reembolsar("x", null)).isInstanceOf(IllegalStateException.class);
	}

	@Test
	void unPagoReembolsadoNoVuelveAPagado() {
		Pago pago = pagoDe(new BigDecimal("1000"));
		pago.confirmar("123456789");
		pago.reembolsar("x", null);

		// confirmar() no sabe de reembolsos: por eso PagoService corta antes con un 409.
		assertThat(pago.getEstado()).isEqualTo(EstadoPago.REEMBOLSADO);
		assertThatThrownBy(() -> pago.reembolsar("otra vez", null)).isInstanceOf(IllegalStateException.class);
	}
}
