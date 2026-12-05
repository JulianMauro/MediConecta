package com.mediconecta.ia;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.mediconecta.integracion.CortaCircuito;


/**
 * Unica puerta de la app hacia la IA. Concentra lo que todo uso necesita:
 *   - tapa los datos personales antes de mandar nada afuera;
 *   - si la IA no esta, falla o tarda, devuelve vacio y quien llama sigue sin ella;
 *   - despues de varios fallos seguidos deja de llamar por un rato;
 *   - registra para que se uso y cuanto tardo, nunca el contenido.
 */
@Service
public class GatewayIA {

	private static final Logger log = LoggerFactory.getLogger(GatewayIA.class);
	private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+");
	/** DNI, telefono, tarjeta: 7 digitos o mas, aunque esten separados por puntos, espacios o guiones. */
	private static final Pattern NUMERO_LARGO = Pattern.compile("\\+?\\d(?:[ .-]?\\d){6,}");

	private final ProveedorIA proveedor;
	private final CortaCircuito cortaCircuito = new CortaCircuito(3, Duration.ofMinutes(1));

	public GatewayIA(ProveedorIA proveedor) {
		this.proveedor = proveedor;
	}

	public <T> Optional<T> consultar(String uso, String instrucciones, String datos, Class<T> formato) {
		if (!proveedor.habilitado() || cortaCircuito.abierto()) {
			return Optional.empty();
		}
		Instant inicio = Instant.now();
		try {
			T respuesta = proveedor.completar(instrucciones, sinDatosPersonales(datos), formato);
			cortaCircuito.exito();
			log.info("IA: {} en {} ms", uso, Duration.between(inicio, Instant.now()).toMillis());
			return Optional.ofNullable(respuesta);
		} catch (RuntimeException e) {
			cortaCircuito.fallo();
			log.warn("IA: {} fallo a los {} ms ({})", uso, Duration.between(inicio, Instant.now()).toMillis(),
					e.getClass().getSimpleName());
			return Optional.empty();
		}
	}

	static String sinDatosPersonales(String texto) {
		return NUMERO_LARGO.matcher(EMAIL.matcher(texto).replaceAll("[email]")).replaceAll("[numero]");
	}
}
