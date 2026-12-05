package com.mediconecta.mensajeria.salida;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jms.JmsException;
import org.springframework.jms.core.JmsTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import com.mediconecta.mensajeria.config.JmsConfig;

import jakarta.jms.ConnectionFactory;
import jakarta.jms.TextMessage;


/**
 * Pasa los mensajes de la bandeja de salida al broker. Con el broker caido no se pierde nada:
 * las filas quedan pendientes y se reintentan hasta que vuelva.
 *
 * Primero se manda y despues se marca como enviado. Si la app se corta justo en el medio, el
 * mensaje sale de nuevo: la entrega es "al menos una vez" y el repetido lo descarta ConsumoUnico.
 */
@Component
public class PublicadorSalida {

	private static final Logger log = LoggerFactory.getLogger(PublicadorSalida.class);
	private static final Duration PAUSA_SIN_BROKER = Duration.ofSeconds(3);
	private static final Duration GUARDAR_ENVIADOS = Duration.ofDays(7);

	private final MensajeSalienteRepository repository;
	private final TransactionTemplate transaccion;
	private final JmsTemplate cola;
	private final JmsTemplate topico;
	private final boolean activo;
	/** Null = el broker responde. Si no, hasta cuando no vale la pena volver a probar. */
	private Instant esperarHasta;

	public PublicadorSalida(MensajeSalienteRepository repository, TransactionTemplate transaccion,
			ConnectionFactory connectionFactory,
			@Value("${app.mensajeria.salida.activa:true}") boolean activo) {
		this.repository = repository;
		this.transaccion = transaccion;
		this.cola = template(connectionFactory, false);
		this.topico = template(connectionFactory, true);
		this.activo = activo;
	}

	/**
	 * Sesion NO transaccional, a diferencia del JmsTemplate de la app: el envio tiene que estar
	 * confirmado por el broker antes de marcar la fila, no despues del commit de la base.
	 */
	private static JmsTemplate template(ConnectionFactory connectionFactory, boolean topico) {
		JmsTemplate template = new JmsTemplate(connectionFactory);
		template.setPubSubDomain(topico);
		template.setSessionTransacted(false);
		template.setExplicitQosEnabled(true);
		return template;
	}

	@Scheduled(initialDelay = 3_000, fixedDelayString = "${app.mensajeria.salida.intervalo-ms:500}")
	public void publicarPendientes() {
		if (!activo || (esperarHasta != null && Instant.now().isBefore(esperarHasta))) {
			return;
		}
		transaccion.executeWithoutResult(estado -> publicarLote());
	}

	private void publicarLote() {
		List<MensajeSaliente> pendientes = repository.findTop50ByFechaEnvioIsNullOrderByIdAsc();
		for (MensajeSaliente mensaje : pendientes) {
			try {
				enviar(mensaje);
			} catch (JmsException e) {
				if (esperarHasta == null) {
					log.warn("broker sin respuesta: los mensajes quedan en la bandeja de salida y se reintentan ({})",
							e.getMessage());
				}
				esperarHasta = Instant.now().plus(PAUSA_SIN_BROKER);
				return;
			}
			mensaje.marcarEnviado();
		}
		if (esperarHasta != null && !pendientes.isEmpty()) {
			log.info("broker recuperado: {} mensajes pendientes publicados", pendientes.size());
			esperarHasta = null;
		}
	}

	private void enviar(MensajeSaliente saliente) {
		JmsTemplate template = saliente.isTopico() ? topico : cola;
		template.setTimeToLive(saliente.getVidaMs());
		template.send(saliente.getDestino(), session -> {
			TextMessage mensaje = session.createTextMessage(saliente.getCuerpo());
			mensaje.setStringProperty(JmsConfig.PROPIEDAD_TIPO, saliente.getTipo());
			mensaje.setStringProperty(JmsConfig.PROPIEDAD_ID, saliente.getIdMensaje());
			for (String propiedad : saliente.getPropiedades().split(";")) {
				int igual = propiedad.indexOf('=');
				if (igual > 0) {
					mensaje.setLongProperty(propiedad.substring(0, igual), Long.parseLong(propiedad.substring(igual + 1)));
				}
			}
			return mensaje;
		});
	}

	/** Los enviados se guardan una semana, por si hay que revisar que salio y cuando. */
	@Scheduled(cron = "0 30 4 * * *")
	public void borrarEnviadosViejos() {
		transaccion.executeWithoutResult(
				estado -> repository.borrarEnviadosAntesDe(Instant.now().minus(GUARDAR_ENVIADOS)));
	}
}
