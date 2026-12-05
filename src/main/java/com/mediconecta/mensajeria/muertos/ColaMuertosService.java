package com.mediconecta.mensajeria.muertos;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

import org.apache.activemq.command.ActiveMQMessage;
import org.springframework.http.HttpStatus;
import org.springframework.jms.core.JmsTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import jakarta.jms.ConnectionFactory;
import jakarta.jms.JMSException;
import jakarta.jms.Message;
import jakarta.jms.MessageConsumer;
import jakarta.jms.MessageProducer;
import jakarta.jms.TextMessage;


/**
 * Cola de mensajes muertos (DLQ). ActiveMQ manda ahi lo que fallo despues de los reintentos
 * (ver JmsConfig). Desde aca se consulta y se reprocesa, una vez arreglada la causa.
 */
@Service
public class ColaMuertosService {

	static final String COLA = "ActiveMQ.DLQ";
	private static final int MAXIMO = 100;
	private static final long ESPERA_MS = 1_000;
	/** El id va adentro de un selector JMS: solo se aceptan los caracteres que usa ActiveMQ. */
	private static final Pattern ID_VALIDO = Pattern.compile("[\\w:.\\-]{1,200}");

	private final JmsTemplate jmsTemplate;

	public ColaMuertosService(ConnectionFactory connectionFactory) {
		this.jmsTemplate = new JmsTemplate(connectionFactory);
		this.jmsTemplate.setSessionTransacted(true);
	}

	/** Solo mira: los mensajes siguen en la cola. */
	public List<MensajeMuerto> listar() {
		return jmsTemplate.browse(COLA, (session, browser) -> {
			List<MensajeMuerto> muertos = new ArrayList<>();
			var mensajes = browser.getEnumeration();
			while (mensajes.hasMoreElements() && muertos.size() < MAXIMO) {
				muertos.add(desde((Message) mensajes.nextElement()));
			}
			return muertos;
		});
	}

	/** Lo saca de la DLQ y lo devuelve a su destino, en una sola transaccion del broker. */
	public void reprocesar(String id) {
		if (!ID_VALIDO.matcher(id).matches()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "id de mensaje invalido");
		}
		Boolean encontrado = jmsTemplate.execute(session -> {
			try (MessageConsumer consumidor = session.createConsumer(session.createQueue(COLA),
					"JMSMessageID = '" + id + "'")) {
				Message muerto = consumidor.receive(ESPERA_MS);
				if (muerto == null) {
					return false;
				}
				TextMessage copia = session.createTextMessage(muerto instanceof TextMessage t ? t.getText() : "");
				for (Object nombre : Collections.list(muerto.getPropertyNames())) {
					if (!nombre.toString().startsWith("JMS") && !nombre.toString().startsWith("dlq")) {
						copia.setObjectProperty(nombre.toString(), muerto.getObjectProperty(nombre.toString()));
					}
				}
				try (MessageProducer productor = session.createProducer(((ActiveMQMessage) muerto).getOriginalDestination())) {
					productor.send(copia);
				}
				session.commit();
				return true;
			}
		}, true);
		if (!Boolean.TRUE.equals(encontrado)) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "ese mensaje ya no esta en la cola de muertos");
		}
	}

	private static MensajeMuerto desde(Message mensaje) throws JMSException {
		var original = ((ActiveMQMessage) mensaje).getOriginalDestination();
		return new MensajeMuerto(mensaje.getJMSMessageID(),
				original != null ? original.getQualifiedName() : null,
				mensaje instanceof TextMessage t ? t.getText() : null,
				mensaje.getStringProperty("dlqDeliveryFailureCause"),
				Instant.ofEpochMilli(mensaje.getJMSTimestamp()));
	}
}
