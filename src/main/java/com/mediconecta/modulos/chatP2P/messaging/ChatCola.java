package com.mediconecta.modulos.chatP2P.messaging;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jms.JmsException;
import org.springframework.jms.connection.ConnectionFactoryUtils;
import org.springframework.jms.core.JmsTemplate;
import org.springframework.jms.support.converter.MessageConverter;
import org.springframework.stereotype.Component;

import com.mediconecta.mensajeria.salida.BandejaSalida;

import jakarta.jms.ConnectionFactory;
import jakarta.jms.Destination;
import jakarta.jms.Message;
import jakarta.jms.MessageConsumer;


/**
 * Acceso a la queue chat.p2p. Todas las conversaciones comparten la misma queue: cada
 * mensaje lleva ticketId y destinatarioId como propiedades JMS, y el destinatario lee
 * solo lo suyo con un selector. Asi no hace falta una queue por conversacion.
 *
 * Para leer usa un JmsTemplate propio (no el bean compartido). Los mensajes llevan tiempo de
 * vida, para que un chat abandonado no los deje en el broker para siempre.
 *
 * La sesion es transaccional y se sincroniza con la transaccion de la base: lo leido se saca de la queue recien cuando el commit
 * (que marca fechaEntrega) salio bien; si falla, los mensajes vuelven a quedar pendientes.
 */
@Component
public class ChatCola {

	static final String PROPIEDAD_TICKET = "ticketId";
	static final String PROPIEDAD_DESTINATARIO = "destinatarioId";

	private static final Duration TIEMPO_DE_VIDA = Duration.ofDays(1);
	private static final Logger log = LoggerFactory.getLogger(ChatCola.class);
	/** Con receiveNoWait ActiveMQ devuelve null si el broker todavia no despacho el mensaje al consumer. */
	private static final long ESPERA_LECTURA_MS = 300;
	private static final int MAXIMO_POR_LECTURA = 50;

	private final BandejaSalida bandejaSalida;
	private final ConnectionFactory connectionFactory;
	private final JmsTemplate jmsTemplate;
	private final MessageConverter messageConverter;
	private final String destino;

	public ChatCola(BandejaSalida bandejaSalida, ConnectionFactory connectionFactory, MessageConverter messageConverter,
			@Value("${app.mensajeria.chat-p2p}") String destino) {
		JmsTemplate template = new JmsTemplate(connectionFactory);
		template.setSessionTransacted(true);
		this.bandejaSalida = bandejaSalida;
		this.connectionFactory = connectionFactory;
		this.jmsTemplate = template;
		this.messageConverter = messageConverter;
		this.destino = destino;
	}

	/** Sale por la bandeja de salida: con el broker caido el mensaje se guarda y llega cuando vuelve. */
	public void enviar(ChatMensajeJms mensaje) {
		bandejaSalida.aCola(destino, mensaje,
				Map.of(PROPIEDAD_TICKET, mensaje.ticketId(), PROPIEDAD_DESTINATARIO, mensaje.destinatarioId()),
				TIEMPO_DE_VIDA);
	}

	/**
	 * Consume (y por lo tanto saca de la queue) los mensajes pendientes para ese destinatario
	 * en ese ticket. Un solo consumer para toda la lectura: con un consumer por mensaje, en
	 * una sesion transaccional ActiveMQ retiene hasta el commit lo que cada uno precargo.
	 * Con el broker caido devuelve vacio: los mensajes siguen guardados y llegan despues.
	 */
	public List<ChatMensajeJms> recibirPendientes(Long ticketId, Long destinatarioId) {
		try {
			return drenar(ticketId, destinatarioId);
		} catch (JmsException e) {
			log.warn("chat sin broker, no se pueden leer mensajes nuevos: {}", e.getMessage());
			return List.of();
		}
	}

	private List<ChatMensajeJms> drenar(Long ticketId, Long destinatarioId) {
		return jmsTemplate.execute(session -> {
			Destination queue = session.createQueue(destino);
			try (MessageConsumer consumer = session.createConsumer(queue, selector(ticketId, destinatarioId))) {
				List<ChatMensajeJms> recibidos = new ArrayList<>();
				Message mensaje;
				while (recibidos.size() < MAXIMO_POR_LECTURA && (mensaje = consumer.receive(ESPERA_LECTURA_MS)) != null) {
					recibidos.add((ChatMensajeJms) messageConverter.fromMessage(mensaje));
				}
				// execute() no confirma la sesion por su cuenta (solo send/receive lo hacen). Dentro de
				// un @Transactional la confirma Spring despues del commit de la base; fuera, aca.
				if (session.getTransacted() && !ConnectionFactoryUtils.isSessionTransactional(session, connectionFactory)) {
					session.commit();
				}
				return recibidos;
			}
		}, true);
	}

	static String selector(Long ticketId, Long destinatarioId) {
		return PROPIEDAD_TICKET + " = " + ticketId + " AND " + PROPIEDAD_DESTINATARIO + " = " + destinatarioId;
	}
}
