package com.mediconecta.web.idempotencia;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;


/** Un POST hecho con Idempotency-Key y la respuesta que dio. estado null = todavia se esta procesando. */
@Entity
@Table(name = "pedido_idempotente")
public class PedidoIdempotente {

	static final int MAXIMO_CUERPO = 100_000;

	/** SHA-256 de usuario + ruta + clave: la misma clave de otro usuario es otro pedido. */
	@Id
	@Column(length = 64)
	private String id;

	/** SHA-256 de lo que se mando, para detectar que reusen la clave con otros datos. */
	@Column(nullable = false, length = 64)
	private String huella;

	@Column(nullable = false)
	private Instant fecha;

	private Integer estado;

	@Column(name = "tipo_contenido", length = 100)
	private String tipoContenido;

	@Column(length = MAXIMO_CUERPO)
	private String cuerpo;

	protected PedidoIdempotente() {
	}

	PedidoIdempotente(String id, String huella) {
		this.id = id;
		this.huella = huella;
		this.fecha = Instant.now();
	}

	void completar(int estado, String tipoContenido, String cuerpo) {
		this.estado = estado;
		this.tipoContenido = tipoContenido;
		this.cuerpo = cuerpo;
	}

	String getHuella() {
		return huella;
	}

	Instant getFecha() {
		return fecha;
	}

	Integer getEstado() {
		return estado;
	}

	String getTipoContenido() {
		return tipoContenido;
	}

	String getCuerpo() {
		return cuerpo;
	}
}
