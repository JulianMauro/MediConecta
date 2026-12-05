package com.mediconecta.mensajeria.muertos;

import java.time.Instant;


/** Un mensaje que no se pudo procesar: de donde venia, que traia y por que fallo. */
public record MensajeMuerto(String id, String destinoOriginal, String cuerpo, String causa, Instant fecha) {
}
