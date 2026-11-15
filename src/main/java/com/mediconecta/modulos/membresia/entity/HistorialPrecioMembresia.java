package com.mediconecta.modulos.membresia.entity;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Cada vez que cambia el precio (o la tarifa por minuto extra) de un plan queda una fila:
 * cuanto era, cuanto paso a ser, quien lo cambio y cuando. La primera fila de un plan, la del
 * alta, no tiene valores anteriores.
 */
@Entity
@Table(name = "historial_precio_membresia", indexes = @Index(name = "idx_historial_precio_plan", columnList = "membresia_id, fecha"))
public class HistorialPrecioMembresia {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "membresia_id", nullable = false)
	private Membresia membresia;

	@Column(name = "precio_anterior", precision = 10, scale = 2)
	private BigDecimal precioAnterior;

	@Column(name = "precio_nuevo", nullable = false, precision = 10, scale = 2)
	private BigDecimal precioNuevo;

	@Column(name = "tarifa_anterior", precision = 10, scale = 2)
	private BigDecimal tarifaAnterior;

	@Column(name = "tarifa_nueva", nullable = false, precision = 10, scale = 2)
	private BigDecimal tarifaNueva;

	@Column(name = "admin_email", length = 150)
	private String adminEmail;

	@Column(nullable = false)
	private Instant fecha;

	protected HistorialPrecioMembresia() {
	}

	public HistorialPrecioMembresia(Membresia membresia, BigDecimal precioAnterior, BigDecimal precioNuevo,
			BigDecimal tarifaAnterior, BigDecimal tarifaNueva, String adminEmail) {
		this.membresia = membresia;
		this.precioAnterior = precioAnterior;
		this.precioNuevo = precioNuevo;
		this.tarifaAnterior = tarifaAnterior;
		this.tarifaNueva = tarifaNueva;
		this.adminEmail = adminEmail;
		this.fecha = Instant.now();
	}

	public Long getId() {
		return id;
	}

	public Membresia getMembresia() {
		return membresia;
	}

	public BigDecimal getPrecioAnterior() {
		return precioAnterior;
	}

	public BigDecimal getPrecioNuevo() {
		return precioNuevo;
	}

	public BigDecimal getTarifaAnterior() {
		return tarifaAnterior;
	}

	public BigDecimal getTarifaNueva() {
		return tarifaNueva;
	}

	public String getAdminEmail() {
		return adminEmail;
	}

	public Instant getFecha() {
		return fecha;
	}
}
