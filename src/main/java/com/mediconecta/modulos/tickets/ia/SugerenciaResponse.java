package com.mediconecta.modulos.tickets.ia;


/** respuesta null = no hay sugerencia, y aviso dice por que. */
public record SugerenciaResponse(String respuesta, String aviso) {
}
