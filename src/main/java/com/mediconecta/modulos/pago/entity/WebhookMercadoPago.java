package com.mediconecta.modulos.pago.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/**
 * Cada notificacion que llego del webhook de Mercado Pago, con lo que se hizo con ella. Sirve
 * para ver desde el panel que MP avisó, cual fallo y reprocesarla sin esperar a que MP reintente.
 */
@Entity
@Table(name = "webhook_mercadopago", indexes = @Index(name = "idx_webhook_fecha", columnList = "fecha_recepcion"))
public class WebhookMercadoPago {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "fecha_recepcion", nullable = false)
	private Instant fechaRecepcion;

	/** "payment", "merchant_order", etc. Puede venir vacio. */
	@Column(length = 40)
	private String tipo;

	@Column(name = "payment_id", length = 60)
	private String paymentId;

	@Column(name = "request_id", length = 100)
	private String requestId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private ResultadoWebhook resultado;

	@Column(length = 500)
	private String detalle;

	@Column(name = "fecha_resolucion")
	private Instant fechaResolucion;

	/** Cuantas veces se reproceso a mano desde el panel. */
	@Column(nullable = false, columnDefinition = "integer default 0 not null")
	private int reintentos;

	protected WebhookMercadoPago() {
	}

	public WebhookMercadoPago(String tipo, String paymentId, String requestId) {
		this.fechaRecepcion = Instant.now();
		this.tipo = recortar(tipo, 40);
		this.paymentId = recortar(paymentId, 60);
		this.requestId = recortar(requestId, 100);
		this.resultado = ResultadoWebhook.RECIBIDO;
	}

	public void resolver(ResultadoWebhook resultado, String detalle) {
		this.resultado = resultado;
		this.detalle = recortar(detalle, 500);
		this.fechaResolucion = Instant.now();
	}

	public void contarReintento() {
		this.reintentos++;
	}

	private static String recortar(String texto, int max) {
		if (texto == null) {
			return null;
		}
		return texto.length() <= max ? texto : texto.substring(0, max);
	}

	public Long getId() {
		return id;
	}

	public Instant getFechaRecepcion() {
		return fechaRecepcion;
	}

	public String getTipo() {
		return tipo;
	}

	public String getPaymentId() {
		return paymentId;
	}

	public String getRequestId() {
		return requestId;
	}

	public ResultadoWebhook getResultado() {
		return resultado;
	}

	public String getDetalle() {
		return detalle;
	}

	public Instant getFechaResolucion() {
		return fechaResolucion;
	}

	public int getReintentos() {
		return reintentos;
	}
}
