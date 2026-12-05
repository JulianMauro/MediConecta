package com.mediconecta.modulos.viaje.messaging;

import java.time.Instant;


/** Lo que se publica en el topico viaje.eventos cada vez que termina un viaje. */
public record ViajeFinalizadoEvento(Long viajeId, Long usuarioId, long minutos, Instant fechaFin) {
}
