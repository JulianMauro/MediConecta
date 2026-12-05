package com.mediconecta.mensajeria.consumo;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;


/** Un mensaje que un consumidor ya proceso. La clave (consumidor + id del mensaje) no se puede repetir. */
@Entity
@Table(name = "mensaje_procesado")
public class MensajeProcesado {

	@Id
	@Column(length = 250)
	private String clave;

	@Column(nullable = false)
	private Instant fecha;

	protected MensajeProcesado() {
	}

	MensajeProcesado(String clave) {
		this.clave = clave;
		this.fecha = Instant.now();
	}
}
