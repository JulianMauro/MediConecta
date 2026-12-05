package com.mediconecta.mensajeria.consumo;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;


/**
 * Consumidor idempotente: el broker puede entregar el mismo mensaje mas de una vez, y aca se
 * procesa una sola. El registro se guarda en la misma transaccion que la accion: si la accion
 * falla no queda registro y el reintento la vuelve a ejecutar.
 *
 * La clave incluye al consumidor porque en un topico el mismo mensaje le llega a varios.
 */
@Component
public class ConsumoUnico {

	private static final Logger log = LoggerFactory.getLogger(ConsumoUnico.class);

	private final MensajeProcesadoRepository repository;

	public ConsumoUnico(MensajeProcesadoRepository repository) {
		this.repository = repository;
	}

	@Transactional
	public void procesar(String consumidor, String idMensaje, Runnable accion) {
		String clave = consumidor + ":" + idMensaje;
		if (repository.existsById(clave)) {
			log.info("mensaje repetido, se descarta: {}", clave);
			return;
		}
		repository.save(new MensajeProcesado(clave));
		accion.run();
	}
}
