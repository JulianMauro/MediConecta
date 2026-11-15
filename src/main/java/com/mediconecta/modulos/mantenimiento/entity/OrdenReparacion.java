package com.mediconecta.modulos.mantenimiento.entity;

import java.math.BigDecimal;
import java.time.Instant;

import com.mediconecta.modulos.flota.entity.Bicicleta;
import com.mediconecta.modulos.usuario.entity.Usuario;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Una visita de una bici al taller. Mientras esta ABIERTA la bici esta EN_REPARACION en un
 * almacen; al cerrarla vuelve DESACTIVADA (lista para que un admin la despliegue de nuevo).
 * Las ordenes cerradas son el historial de la bici y marcan desde cuando se cuentan los
 * viajes para el proximo service preventivo.
 */
@Entity
@Table(name = "orden_reparacion", indexes = @Index(name = "idx_orden_bici_estado", columnList = "bicicleta_id, estado"))
public class OrdenReparacion {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "bicicleta_id", nullable = false)
	private Bicicleta bicicleta;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private TipoOrden tipo;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private EstadoOrden estado;

	@Column(nullable = false, length = 300)
	private String motivo;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "abierta_por_id", nullable = false)
	private Usuario abiertaPor;

	@Column(name = "fecha_apertura", nullable = false)
	private Instant fechaApertura;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "cerrada_por_id")
	private Usuario cerradaPor;

	@Column(name = "fecha_cierre")
	private Instant fechaCierre;

	/** Que se hizo. Obligatoria al cerrar. */
	@Column(length = 300)
	private String resolucion;

	@Column(precision = 10, scale = 2)
	private BigDecimal costo;

	protected OrdenReparacion() {
	}

	public OrdenReparacion(Bicicleta bicicleta, TipoOrden tipo, String motivo, Usuario abiertaPor) {
		this.bicicleta = bicicleta;
		this.tipo = tipo;
		this.motivo = motivo;
		this.abiertaPor = abiertaPor;
		this.estado = EstadoOrden.ABIERTA;
		this.fechaApertura = Instant.now();
	}

	public void cerrar(Usuario admin, String resolucion, BigDecimal costo) {
		if (estado == EstadoOrden.CERRADA) {
			throw new IllegalStateException("la orden " + id + " ya estaba cerrada");
		}
		this.estado = EstadoOrden.CERRADA;
		this.cerradaPor = admin;
		this.resolucion = resolucion;
		this.costo = costo;
		this.fechaCierre = Instant.now();
	}

	public Long getId() {
		return id;
	}

	public Bicicleta getBicicleta() {
		return bicicleta;
	}

	public TipoOrden getTipo() {
		return tipo;
	}

	public EstadoOrden getEstado() {
		return estado;
	}

	public String getMotivo() {
		return motivo;
	}

	public Usuario getAbiertaPor() {
		return abiertaPor;
	}

	public Instant getFechaApertura() {
		return fechaApertura;
	}

	public Usuario getCerradaPor() {
		return cerradaPor;
	}

	public Instant getFechaCierre() {
		return fechaCierre;
	}

	public String getResolucion() {
		return resolucion;
	}

	public BigDecimal getCosto() {
		return costo;
	}
}
