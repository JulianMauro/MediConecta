package com.mediconecta.mensajeria.salida;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.json.JsonMapper;


/**
 * Unica forma de mandar un mensaje desde el negocio. No habla con el broker: guarda el mensaje
 * en la base y PublicadorSalida lo manda despues. Por eso una operacion del usuario (crear un
 * ticket, devolver una bici) no falla ni espera aunque ActiveMQ este apagado.
 *
 * MANDATORY: exige la transaccion del que llama. Es lo que garantiza que el mensaje y el dato
 * se confirmen juntos; sin transaccion abierta es un error de programacion y falla.
 */
@Component
public class BandejaSalida {

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private final MensajeSalienteRepository repository;

	public BandejaSalida(MensajeSalienteRepository repository) {
		this.repository = repository;
	}

	/** A una cola: lo procesa un solo consumidor. */
	@Transactional(propagation = Propagation.MANDATORY)
	public void aCola(String destino, Object mensaje) {
		guardar(destino, false, mensaje, Map.of(), Duration.ZERO);
	}

	/** A una cola, con propiedades para filtrar por selector y tiempo de vida en el broker. */
	@Transactional(propagation = Propagation.MANDATORY)
	public void aCola(String destino, Object mensaje, Map<String, Long> propiedades, Duration vida) {
		guardar(destino, false, mensaje, propiedades, vida);
	}

	/** A un topico: lo reciben todos los suscriptores. */
	@Transactional(propagation = Propagation.MANDATORY)
	public void aTopico(String destino, Object mensaje) {
		guardar(destino, true, mensaje, Map.of(), Duration.ZERO);
	}

	private void guardar(String destino, boolean topico, Object mensaje, Map<String, Long> propiedades, Duration vida) {
		String props = propiedades.entrySet().stream()
				.map(e -> e.getKey() + "=" + e.getValue())
				.collect(Collectors.joining(";"));
		repository.save(new MensajeSaliente(UUID.randomUUID().toString(), destino, topico,
				mensaje.getClass().getName(), JSON.writeValueAsString(mensaje), props, vida.toMillis()));
	}
}
