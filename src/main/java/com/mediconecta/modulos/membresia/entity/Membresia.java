package com.mediconecta.modulos.membresia.entity;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;


/**
 * Catalogo de planes. Todo plan hay que contratarlo y pagarlo antes de poder viajar:
 * no hay tarifa "pay as you go" automatica. Mientras el plan esta vigente, limita
 * cuantos viajes por dia y cuanto tiempo de espera hay entre uno y el siguiente.
 */
@Entity
@Table(name = "membresia")
public class Membresia {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, length = 100)
	private String nombre;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private TipoMembresia tipo;

	/** Minutos de viaje permitidos antes de considerarse tiempo excedido. */
	@Column(name = "tiempo_permitido_minutos", nullable = false)
	private int tiempoPermitidoMinutos;

	@Column(nullable = false, precision = 10, scale = 2)
	private BigDecimal precio;

	/** Cobro por cada minuto que un viaje se pasa de tiempoPermitidoMinutos. */
	@Column(name = "tarifa_minuto_extra", nullable = false, precision = 10, scale = 2)
	private BigDecimal tarifaMinutoExtra;

	/** Cuantos viajes puede iniciar el usuario por dia mientras este plan esta vigente. */
	@Column(name = "viajes_por_dia", nullable = false)
	private int viajesPorDia;

	/** Minutos de espera obligatorios entre que se devuelve una bici y se puede sacar otra. */
	@Column(name = "tiempo_espera_minutos", nullable = false)
	private int tiempoEsperaMinutos;

	@Column(nullable = false)
	private boolean activa;

	/** Beneficios y condiciones, en texto libre, para mostrarlos en la pagina de planes. */
	@Column(length = 500)
	private String descripcion;

	/** Plan promocional: de oferta, por tiempo limitado si tiene promoHasta. */
	@Column(nullable = false, columnDefinition = "boolean default false not null")
	private boolean promocional;

	/** Hasta cuando se puede contratar un plan promocional. Null = sin vencimiento. */
	@Column(name = "promo_hasta")
	private Instant promoHasta;

	protected Membresia() {
	}

	public Membresia(String nombre, TipoMembresia tipo, int tiempoPermitidoMinutos, BigDecimal precio,
			BigDecimal tarifaMinutoExtra, int viajesPorDia, int tiempoEsperaMinutos) {
		this.nombre = nombre;
		this.tipo = tipo;
		this.tiempoPermitidoMinutos = tiempoPermitidoMinutos;
		this.precio = precio;
		this.tarifaMinutoExtra = tarifaMinutoExtra;
		this.viajesPorDia = viajesPorDia;
		this.tiempoEsperaMinutos = tiempoEsperaMinutos;
		this.activa = true;
	}

	public void desactivar() {
		this.activa = false;
	}

	public void reactivar() {
		this.activa = true;
	}

	/** Cambia las condiciones del plan. Las suscripciones ya contratadas no se tocan: el viaje ya guarda el plan con el que corrio. */
	public void actualizar(String nombre, TipoMembresia tipo, int tiempoPermitidoMinutos, BigDecimal precio,
			BigDecimal tarifaMinutoExtra, int viajesPorDia, int tiempoEsperaMinutos) {
		this.nombre = nombre;
		this.tipo = tipo;
		this.tiempoPermitidoMinutos = tiempoPermitidoMinutos;
		this.precio = precio;
		this.tarifaMinutoExtra = tarifaMinutoExtra;
		this.viajesPorDia = viajesPorDia;
		this.tiempoEsperaMinutos = tiempoEsperaMinutos;
	}

	public void configurarOferta(String descripcion, boolean promocional, Instant promoHasta) {
		this.descripcion = descripcion == null || descripcion.isBlank() ? null : descripcion.trim();
		this.promocional = promocional;
		this.promoHasta = promocional ? promoHasta : null;
	}

	/** Un plan promocional vencido deja de poder contratarse aunque siga marcado como activo. */
	public boolean promoVencida() {
		return promocional && promoHasta != null && !promoHasta.isAfter(Instant.now());
	}

	/** Se puede contratar hoy: activo y, si es promocional, dentro de su plazo. */
	public boolean disponible() {
		return activa && !promoVencida();
	}

	public Long getId() {
		return id;
	}

	public String getNombre() {
		return nombre;
	}

	public TipoMembresia getTipo() {
		return tipo;
	}

	public int getTiempoPermitidoMinutos() {
		return tiempoPermitidoMinutos;
	}

	public BigDecimal getPrecio() {
		return precio;
	}

	public BigDecimal getTarifaMinutoExtra() {
		return tarifaMinutoExtra;
	}

	public int getViajesPorDia() {
		return viajesPorDia;
	}

	public int getTiempoEsperaMinutos() {
		return tiempoEsperaMinutos;
	}

	public boolean isActiva() {
		return activa;
	}

	public String getDescripcion() {
		return descripcion;
	}

	public boolean isPromocional() {
		return promocional;
	}

	public Instant getPromoHasta() {
		return promoHasta;
	}
}
