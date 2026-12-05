package com.mediconecta.modulos.tickets.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jms.annotation.JmsListener;
import org.springframework.jms.support.JmsHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

import com.mediconecta.mensajeria.config.JmsConfig;
import com.mediconecta.mensajeria.consumo.ConsumoUnico;
import com.mediconecta.modulos.tickets.entity.Ticket;
import com.mediconecta.modulos.tickets.repository.TicketRepository;


/**
 * Consume tickets.nuevos. Representa al "backend de los admins": en un despliegue con
 * varias instancias, la queue le entrega el mensaje a una sola (competing consumers).
 * Marca fechaNotificacionAdmin para dejar evidencia de que el mensaje se proceso.
 */
@Component
public class TicketListener {

	private static final Logger log = LoggerFactory.getLogger(TicketListener.class);

	private final TicketRepository ticketRepository;
	private final ConsumoUnico consumoUnico;

	public TicketListener(TicketRepository ticketRepository, ConsumoUnico consumoUnico) {
		this.ticketRepository = ticketRepository;
		this.consumoUnico = consumoUnico;
	}

	/** Un mensaje sin id propio (publicado a mano desde la consola) se identifica por el del broker. */
	@JmsListener(destination = "${app.mensajeria.tickets-nuevos}")
	public void recibir(@Payload TicketMensaje mensaje,
			@Header(name = JmsConfig.PROPIEDAD_ID, required = false) String idMensaje,
			@Header(JmsHeaders.MESSAGE_ID) String idDelBroker) {
		consumoUnico.procesar("tickets", idMensaje != null ? idMensaje : idDelBroker, () -> {
			log.info("ticket #{} notificado a los admins (usuario {})", mensaje.ticketId(), mensaje.usuarioId());
			ticketRepository.findById(mensaje.ticketId()).ifPresent(Ticket::marcarNotificado);
		});
	}
}
