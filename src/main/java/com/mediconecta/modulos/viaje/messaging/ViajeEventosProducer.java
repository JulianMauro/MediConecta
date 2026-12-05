package com.mediconecta.modulos.viaje.messaging;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.mediconecta.mensajeria.salida.BandejaSalida;
import com.mediconecta.modulos.viaje.entity.Viaje;


/**
 * Publica en el topico viaje.eventos. Es un topico y no una cola porque a varios modulos les
 * interesa el mismo hecho, y el viaje no tiene que saber cuales: sumar un suscriptor nuevo no
 * toca este codigo.
 */
@Component
public class ViajeEventosProducer {

	private final BandejaSalida bandejaSalida;
	private final String destino;

	public ViajeEventosProducer(BandejaSalida bandejaSalida, @Value("${app.mensajeria.viaje-eventos}") String destino) {
		this.bandejaSalida = bandejaSalida;
		this.destino = destino;
	}

	public void publicarFinalizado(Viaje viaje) {
		bandejaSalida.aTopico(destino, new ViajeFinalizadoEvento(viaje.getId(), viaje.getUsuario().getId(),
				viaje.duracionMinutos(), viaje.getFechaFin()));
	}
}
