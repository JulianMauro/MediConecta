package com.mediconecta.ia;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class GatewayIATest {

	private final Proveedor proveedor = new Proveedor();
	private final GatewayIA gateway = new GatewayIA(proveedor);

	@ParameterizedTest
	@CsvSource({
			"escribime a juana.perez@mail.com.ar,escribime a [email]",
			"mi dni es 30.123.456 gracias,mi dni es [numero] gracias",
			"llamame al +54 11 2233-4455,llamame al [numero]",
			"tarjeta 4509 9535 6623 3704,tarjeta [numero]",
			"la bici 1234 tiene 2 fallas,la bici 1234 tiene 2 fallas" })
	void losDatosPersonalesNoSalenDeLaApp(String original, String enviado) {
		gateway.consultar("prueba", "instrucciones", original, String.class);

		assertThat(proveedor.datosRecibidos).isEqualTo(enviado);
	}

	@Test
	void siElProveedorFallaDevuelveVacio() {
		proveedor.respuesta = () -> {
			throw new IllegalStateException("caido");
		};

		assertThat(gateway.consultar("prueba", "", "", String.class)).isEmpty();
	}

	@Test
	void despuesDeTresFallosSeguidosNoLoLlamaMas() {
		proveedor.respuesta = () -> {
			throw new IllegalStateException("caido");
		};
		for (int i = 0; i < 5; i++) {
			gateway.consultar("prueba", "", "", String.class);
		}

		assertThat(proveedor.llamadas).isEqualTo(3);
	}

	@Test
	void sinApiKeyNiLoIntenta() {
		proveedor.habilitado = false;

		assertThat(gateway.consultar("prueba", "", "", String.class)).isEmpty();
		assertThat(proveedor.llamadas).isZero();
	}

	private static final class Proveedor implements ProveedorIA {

		private boolean habilitado = true;
		private int llamadas;
		private String datosRecibidos;
		private Supplier<Object> respuesta = () -> "ok";

		@Override
		public boolean habilitado() {
			return habilitado;
		}

		@Override
		public <T> T completar(String instrucciones, String datos, Class<T> formato) {
			llamadas++;
			datosRecibidos = datos;
			return formato.cast(respuesta.get());
		}
	}
}
