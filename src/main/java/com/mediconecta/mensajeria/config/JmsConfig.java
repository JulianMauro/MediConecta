package com.mediconecta.mensajeria.config;

import org.apache.activemq.ActiveMQConnectionFactory;
import org.apache.activemq.RedeliveryPolicy;
import org.springframework.boot.activemq.autoconfigure.ActiveMQConnectionFactoryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jms.support.converter.JacksonJsonMessageConverter;
import org.springframework.jms.support.converter.MessageConverter;
import org.springframework.jms.support.converter.MessageType;


/**
 * Hace que los mensajes viajen como TextMessage con JSON en vez de ObjectMessage con la clase
 * Java serializada: el body queda legible en la consola de ActiveMQ.
 *
 * El nombre de la clase viaja aparte, en la propiedad JMS "_tipo" (no en el body): sin
 * ella el conversor no sabe a que clase deserializar al recibir. Solo se aceptan clases
 * de los paquetes listados (comparacion exacta, no por prefijo), para que un mensaje
 * ajeno no pueda pedir instanciar cualquier clase. Un modulo nuevo con mensajeria
 * tiene que agregar su paquete aca.
 */
@Configuration
public class JmsConfig {

	public static final String PROPIEDAD_TIPO = "_tipo";
	/** Id propio del mensaje (no el JMSMessageID, que cambia si se publica de nuevo). */
	public static final String PROPIEDAD_ID = "idMensaje";

	/** Despues de estos reintentos, el broker manda el mensaje a la cola de muertos. */
	static final int REINTENTOS = 3;
	private static final int TIMEOUT_CONEXION_MS = 3_000;

	@Bean
	public MessageConverter jacksonJmsMessageConverter() {
		JacksonJsonMessageConverter converter = new JacksonJsonMessageConverter();
		converter.setTargetType(MessageType.TEXT);
		converter.setTypeIdPropertyName(PROPIEDAD_TIPO);
		converter.setTrustedPackages(
				"com.mediconecta.modulos.tickets.messaging",
				"com.mediconecta.modulos.chatP2P.messaging",
				"com.mediconecta.modulos.viaje.messaging");
		return converter;
	}

	@Bean
	public ActiveMQConnectionFactoryCustomizer limitesDelBroker() {
		return JmsConfig::aplicarLimites;
	}

	/** Reintentos acotados (1 s, 2 s, 4 s) y timeout de conexion corto: el de fabrica espera 30 s. */
	static void aplicarLimites(ActiveMQConnectionFactory factory) {
		RedeliveryPolicy politica = factory.getRedeliveryPolicy();
		politica.setMaximumRedeliveries(REINTENTOS);
		politica.setInitialRedeliveryDelay(1_000);
		politica.setRedeliveryDelay(1_000);
		politica.setUseExponentialBackOff(true);
		politica.setBackOffMultiplier(2);

		String url = factory.getBrokerURL();
		if (url.startsWith("tcp:") && !url.contains("connectionTimeout")) {
			factory.setBrokerURL(url + (url.contains("?") ? "&" : "?") + "connectionTimeout=" + TIMEOUT_CONEXION_MS);
		}
	}
}
