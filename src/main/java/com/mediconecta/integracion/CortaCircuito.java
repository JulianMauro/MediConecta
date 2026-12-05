package com.mediconecta.integracion;

import java.time.Duration;
import java.time.Instant;


/**
 * Circuit breaker: si un sistema externo falla varias veces seguidas, deja de llamarlo por un
 * rato. Asi el usuario recibe la respuesta alternativa al instante, en vez de esperar otro
 * timeout, y el otro sistema tiene aire para recuperarse.
 */
public class CortaCircuito {

	private final int fallosParaAbrir;
	private final Duration pausa;
	private int fallosSeguidos;
	private Instant abiertoHasta = Instant.MIN;

	public CortaCircuito(int fallosParaAbrir, Duration pausa) {
		this.fallosParaAbrir = fallosParaAbrir;
		this.pausa = pausa;
	}

	/** true = no llamar. Pasada la pausa deja probar de nuevo; si vuelve a fallar, se abre otra vez. */
	public synchronized boolean abierto() {
		return Instant.now().isBefore(abiertoHasta);
	}

	public synchronized void exito() {
		fallosSeguidos = 0;
	}

	public synchronized void fallo() {
		fallosSeguidos++;
		if (fallosSeguidos >= fallosParaAbrir) {
			abiertoHasta = Instant.now().plus(pausa);
		}
	}
}
