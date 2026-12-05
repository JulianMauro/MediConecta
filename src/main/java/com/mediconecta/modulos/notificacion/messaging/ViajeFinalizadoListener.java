package com.mediconecta.modulos.notificacion.messaging;

import org.springframework.jms.annotation.JmsListener;
import org.springframework.jms.support.JmsHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

import com.mediconecta.mensajeria.config.JmsConfig;
import com.mediconecta.mensajeria.consumo.ConsumoUnico;
import com.mediconecta.modulos.notificacion.entity.TipoNotificacion;
import com.mediconecta.modulos.notificacion.service.NotificacionService;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;
import com.mediconecta.modulos.viaje.messaging.ViajeFinalizadoEvento;
import com.mediconecta.modulos.viaje.repository.ViajeRepository;


/** Suscriptor 2 de viaje.eventos: le avisa al usuario que su viaje quedo cerrado. */
@Component
public class ViajeFinalizadoListener {

	private final NotificacionService notificacionService;
	private final UsuarioRepository usuarioRepository;
	private final ViajeRepository viajeRepository;
	private final ConsumoUnico consumoUnico;

	public ViajeFinalizadoListener(NotificacionService notificacionService, UsuarioRepository usuarioRepository,
			ViajeRepository viajeRepository, ConsumoUnico consumoUnico) {
		this.notificacionService = notificacionService;
		this.usuarioRepository = usuarioRepository;
		this.viajeRepository = viajeRepository;
		this.consumoUnico = consumoUnico;
	}

	@JmsListener(destination = "${app.mensajeria.viaje-eventos}", subscription = "notificaciones",
			containerFactory = "topicoListenerFactory")
	public void recibir(@Payload ViajeFinalizadoEvento evento,
			@Header(name = JmsConfig.PROPIEDAD_ID, required = false) String idMensaje,
			@Header(JmsHeaders.MESSAGE_ID) String idDelBroker) {
		consumoUnico.procesar("notificaciones", idMensaje != null ? idMensaje : idDelBroker, () -> notificar(evento));
	}

	private void notificar(ViajeFinalizadoEvento evento) {
		notificacionService.crear(
				usuarioRepository.findById(evento.usuarioId()).orElseThrow(),
				viajeRepository.findById(evento.viajeId()).orElse(null),
				TipoNotificacion.VIAJE_FINALIZADO,
				"Tu viaje termino: duro " + evento.minutos() + (evento.minutos() == 1 ? " minuto." : " minutos."));
	}
}
