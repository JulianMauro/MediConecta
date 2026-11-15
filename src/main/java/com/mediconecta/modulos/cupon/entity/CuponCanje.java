package com.mediconecta.modulos.cupon.entity;

import java.math.BigDecimal;
import java.time.Instant;

import com.mediconecta.modulos.pago.entity.Pago;
import com.mediconecta.modulos.usuario.entity.Usuario;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Un uso de un cupon: quien, en que pago y cuanto descontaron. Un canje cuyo pago se rechazo o
 * se anulo no cuenta como uso (ver CuponCanjeRepository), asi que el cupon se puede volver a usar.
 */
@Entity
@Table(name = "cupon_canje")
public class CuponCanje {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "cupon_id", nullable = false)
	private Cupon cupon;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "usuario_id", nullable = false)
	private Usuario usuario;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "pago_id", nullable = false)
	private Pago pago;

	@Column(nullable = false, precision = 10, scale = 2)
	private BigDecimal descuento;

	@Column(nullable = false)
	private Instant fecha;

	protected CuponCanje() {
	}

	public CuponCanje(Cupon cupon, Usuario usuario, Pago pago, BigDecimal descuento) {
		this.cupon = cupon;
		this.usuario = usuario;
		this.pago = pago;
		this.descuento = descuento;
		this.fecha = Instant.now();
	}

	public Long getId() {
		return id;
	}

	public Cupon getCupon() {
		return cupon;
	}

	public Usuario getUsuario() {
		return usuario;
	}

	public Pago getPago() {
		return pago;
	}

	public BigDecimal getDescuento() {
		return descuento;
	}

	public Instant getFecha() {
		return fecha;
	}
}
