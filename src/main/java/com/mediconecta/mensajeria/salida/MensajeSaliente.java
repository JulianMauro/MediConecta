package com.mediconecta.mensajeria.salida;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;


/**
 * Fila de la bandeja de salida (patron Transactional Outbox): un mensaje que hay que mandar
 * al broker. Se guarda en la MISMA transaccion que el dato que lo origina, asi que existen
 * los dos o ninguno. fechaEnvio null = todavia no salio.
 */
@Entity
@Table(name = "mensaje_saliente", indexes = @Index(name = "idx_mensaje_saliente_envio", columnList = "fecha_envio, id"))
public class MensajeSaliente {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** Viaja como propiedad JMS: con el, el consumidor reconoce un mensaje repetido. */
	@Column(name = "id_mensaje", nullable = false, unique = true, length = 36)
	private String idMensaje;

	@Column(nullable = false, length = 200)
	private String destino;

	/** true = topico (publicacion/suscripcion); false = cola punto a punto. */
	@Column(nullable = false)
	private boolean topico;

	/** Clase del mensaje: es la propiedad "_tipo" que lee el conversor al recibir (ver JmsConfig). */
	@Column(nullable = false, length = 200)
	private String tipo;

	@Column(nullable = false, length = 8000)
	private String cuerpo;

	/** Propiedades numericas para los selectores, "clave=valor;clave=valor". */
	@Column(nullable = false, length = 300)
	private String propiedades;

	/** Tiempo de vida en el broker, en ms. 0 = no vence. */
	@Column(name = "vida_ms", nullable = false)
	private long vidaMs;

	@Column(name = "fecha_creacion", nullable = false)
	private Instant fechaCreacion;

	@Column(name = "fecha_envio")
	private Instant fechaEnvio;

	protected MensajeSaliente() {
	}

	MensajeSaliente(String idMensaje, String destino, boolean topico, String tipo, String cuerpo, String propiedades,
			long vidaMs) {
		this.idMensaje = idMensaje;
		this.destino = destino;
		this.topico = topico;
		this.tipo = tipo;
		this.cuerpo = cuerpo;
		this.propiedades = propiedades;
		this.vidaMs = vidaMs;
		this.fechaCreacion = Instant.now();
	}

	void marcarEnviado() {
		this.fechaEnvio = Instant.now();
	}

	public String getIdMensaje() {
		return idMensaje;
	}

	public String getDestino() {
		return destino;
	}

	public boolean isTopico() {
		return topico;
	}

	public String getTipo() {
		return tipo;
	}

	public String getCuerpo() {
		return cuerpo;
	}

	public String getPropiedades() {
		return propiedades;
	}

	public long getVidaMs() {
		return vidaMs;
	}

	public Instant getFechaEnvio() {
		return fechaEnvio;
	}
}
