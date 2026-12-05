package com.mediconecta.modulos.viaje.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;


/** Acumulado de viajes de un usuario. Lo mantiene el suscriptor del topico, no el cierre del viaje. */
@Entity
@Table(name = "estadistica_viajes")
public class EstadisticaViajes {

	@Id
	@Column(name = "usuario_id")
	private Long usuarioId;

	@Column(nullable = false)
	private long viajes;

	@Column(nullable = false)
	private long minutos;

	protected EstadisticaViajes() {
	}

	public EstadisticaViajes(Long usuarioId) {
		this.usuarioId = usuarioId;
	}

	public void sumar(long minutosDelViaje) {
		this.viajes++;
		this.minutos += minutosDelViaje;
	}

	public long getViajes() {
		return viajes;
	}

	public long getMinutos() {
		return minutos;
	}
}
