package com.mediconecta.modulos.cupon.entity;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

import com.mediconecta.modulos.membresia.entity.Membresia;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Codigo de descuento que el cliente escribe al contratar un plan. */
@Entity
@Table(name = "cupon")
public class Cupon {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** En mayusculas y sin espacios: "VERANO20". */
	@Column(nullable = false, unique = true, length = 40)
	private String codigo;

	@Column(length = 200)
	private String descripcion;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private TipoCupon tipo;

	/** Porcentaje (1 a 100) o monto fijo en pesos, segun el tipo. */
	@Column(nullable = false, precision = 10, scale = 2)
	private BigDecimal valor;

	/** Si tiene plan, solo aplica a ese; null = vale para cualquiera. */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "membresia_id")
	private Membresia membresia;

	@Column(name = "vigente_desde")
	private Instant vigenteDesde;

	@Column(name = "vigente_hasta")
	private Instant vigenteHasta;

	/** Cuantas veces se puede canjear en total. Null = sin tope. */
	@Column(name = "usos_maximos")
	private Integer usosMaximos;

	@Column(nullable = false)
	private boolean activo;

	@Column(name = "fecha_creacion", nullable = false)
	private Instant fechaCreacion;

	protected Cupon() {
	}

	public Cupon(String codigo, String descripcion, TipoCupon tipo, BigDecimal valor, Membresia membresia,
			Instant vigenteDesde, Instant vigenteHasta, Integer usosMaximos) {
		this.activo = true;
		this.fechaCreacion = Instant.now();
		actualizar(codigo, descripcion, tipo, valor, membresia, vigenteDesde, vigenteHasta, usosMaximos);
	}

	public void actualizar(String codigo, String descripcion, TipoCupon tipo, BigDecimal valor, Membresia membresia,
			Instant vigenteDesde, Instant vigenteHasta, Integer usosMaximos) {
		this.codigo = normalizar(codigo);
		this.descripcion = descripcion == null || descripcion.isBlank() ? null : descripcion.trim();
		this.tipo = tipo;
		this.valor = valor;
		this.membresia = membresia;
		this.vigenteDesde = vigenteDesde;
		this.vigenteHasta = vigenteHasta;
		this.usosMaximos = usosMaximos;
	}

	public static String normalizar(String codigo) {
		return codigo == null ? null : codigo.trim().toUpperCase().replaceAll("\\s+", "");
	}

	public void activar() {
		this.activo = true;
	}

	public void desactivar() {
		this.activo = false;
	}

	/** Cuanto se descuenta de un precio: nunca mas que el precio mismo. */
	public BigDecimal descuentoSobre(BigDecimal precio) {
		BigDecimal descuento = tipo == TipoCupon.PORCENTAJE
				? precio.multiply(valor).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP)
				: valor;
		return descuento.min(precio).max(BigDecimal.ZERO);
	}

	public Long getId() {
		return id;
	}

	public String getCodigo() {
		return codigo;
	}

	public String getDescripcion() {
		return descripcion;
	}

	public TipoCupon getTipo() {
		return tipo;
	}

	public BigDecimal getValor() {
		return valor;
	}

	public Membresia getMembresia() {
		return membresia;
	}

	public Instant getVigenteDesde() {
		return vigenteDesde;
	}

	public Instant getVigenteHasta() {
		return vigenteHasta;
	}

	public Integer getUsosMaximos() {
		return usosMaximos;
	}

	public boolean isActivo() {
		return activo;
	}

	public Instant getFechaCreacion() {
		return fechaCreacion;
	}
}
