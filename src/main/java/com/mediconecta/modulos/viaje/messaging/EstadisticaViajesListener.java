package com.mediconecta.modulos.viaje.messaging;

import org.springframework.jms.annotation.JmsListener;
import org.springframework.jms.support.JmsHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

import com.mediconecta.mensajeria.config.JmsConfig;
import com.mediconecta.mensajeria.consumo.ConsumoUnico;
import com.mediconecta.modulos.viaje.service.EstadisticaViajesService;


/**
 * Suscriptor 1 de viaje.eventos: suma el viaje a las estadisticas del usuario. Es el caso donde
 * la idempotencia se nota: sin ConsumoUnico, un mensaje repetido contaria el viaje dos veces.
 */
@Component
public class EstadisticaViajesListener {

	private final EstadisticaViajesService service;
	private final ConsumoUnico consumoUnico;

	public EstadisticaViajesListener(EstadisticaViajesService service, ConsumoUnico consumoUnico) {
		this.service = service;
		this.consumoUnico = consumoUnico;
	}

	@JmsListener(destination = "${app.mensajeria.viaje-eventos}", subscription = "estadisticas",
			containerFactory = "topicoListenerFactory")
	public void recibir(@Payload ViajeFinalizadoEvento evento,
			@Header(name = JmsConfig.PROPIEDAD_ID, required = false) String idMensaje,
			@Header(JmsHeaders.MESSAGE_ID) String idDelBroker) {
		consumoUnico.procesar("estadisticas", idMensaje != null ? idMensaje : idDelBroker,
				() -> service.sumar(evento.usuarioId(), evento.minutos()));
	}
}
