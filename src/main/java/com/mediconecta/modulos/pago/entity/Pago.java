package com.mediconecta.modulos.pago.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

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

import com.mediconecta.modulos.membresia.entity.Membresia;
import com.mediconecta.modulos.membresia.entity.SuscripcionUsuario;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.modulos.viaje.entity.Viaje;


@Entity
@Table(name = "pago", indexes = @Index(name = "idx_pago_estado_resolucion", columnList = "estado, fecha_resolucion"))
public class Pago {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "usuario_id", nullable = false)
	private Usuario usuario;

	/** Null cuando el pago es de una membresia recurrente no ligada a un viaje puntual. */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "viaje_id")
	private Viaje viaje;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "membresia_id")
	private Membresia membresia;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private ConceptoPago concepto;

	@Column(nullable = false, precision = 10, scale = 2)
	private BigDecimal monto;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private EstadoPago estado;

	@Column(name = "fecha_creacion", nullable = false)
	private Instant fechaCreacion;

	@Column(name = "fecha_resolucion")
	private Instant fechaResolucion;

	/** Id de la operacion en la pasarela de pago externa. */
	@Column(name = "referencia_pasarela", length = 100)
	private String referenciaPasarela;

	/**
	 * Lo que viaja a Mercado Pago como external_reference y vuelve en cada pago. No es el
	 * id a secas: si la base se recrea (perfil h2, volumen borrado) los ids se repiten, y
	 * un pago aprobado viejo en MP con external_reference "7" saldaria el pago 7 nuevo.
	 * Se genera una vez, la primera vez que se va al checkout.
	 */
	@Column(name = "referencia_externa", length = 64, unique = true)
	private String referenciaExterna;

	/** Ultima preferencia de Checkout Pro creada para este pago. */
	@Column(name = "preferencia_id", length = 100)
	private String preferenciaId;

	/** La suscripcion que activo este pago (solo en pagos de MEMBRESIA ya confirmados). */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "suscripcion_id")
	private SuscripcionUsuario suscripcion;

	@Column(name = "fecha_reembolso")
	private Instant fechaReembolso;

	@Column(name = "motivo_reembolso", length = 300)
	private String motivoReembolso;

	/** Id del reembolso en la pasarela. Null si se devolvio fuera de Mercado Pago (modo simulado, plata en mano). */
	@Column(name = "referencia_reembolso", length = 100)
	private String referenciaReembolso;

	protected Pago() {
	}

	public Pago(Usuario usuario, Viaje viaje, Membresia membresia, ConceptoPago concepto, BigDecimal monto) {
		this.usuario = usuario;
		this.viaje = viaje;
		this.membresia = membresia;
		this.concepto = concepto;
		this.monto = monto;
		this.estado = EstadoPago.PENDIENTE;
		this.fechaCreacion = Instant.now();
	}

	/**
	 * Confirma el pago. Devuelve true solo si ESTE llamado hizo la transicion.
	 *
	 * La guarda no es defensiva de mas: cuando entre Mercado Pago, la confirmacion
	 * va a llegar por webhook, y MP no garantiza entrega unica — documenta que las
	 * notificaciones pueden repetirse y llegar desordenadas, y las reintenta hasta
	 * recibir un 2xx. Sin esto, cada reintento sobre un pago de MEMBRESIA generaba
	 * una suscripcion nueva. Tambien cubre el doble clic y el reintento de red.
	 *
	 * Que devuelva boolean en vez de tirar excepcion es a proposito: un reintento
	 * no es un error, es el caso normal. Quien llama decide que hacer con el.
	 */
	public boolean confirmar(String referenciaPasarela) {
		if (this.estado == EstadoPago.PAGADO) {
			return false;
		}
		this.estado = EstadoPago.PAGADO;
		this.referenciaPasarela = referenciaPasarela;
		this.fechaResolucion = Instant.now();
		return true;
	}

	/** Un pago ya resuelto no vuelve atras: rechazar solo aplica a los PENDIENTE. */
	public boolean rechazar() {
		if (this.estado != EstadoPago.PENDIENTE) {
			return false;
		}
		this.estado = EstadoPago.RECHAZADO;
		this.fechaResolucion = Instant.now();
		return true;
	}

	/** Cancela un cobro que todavia no se pago. Uno PAGADO no se anula: no hay reintegros. */
	public void anular() {
		if (this.estado == EstadoPago.PAGADO) {
			throw new IllegalStateException("el pago " + id + " ya fue pagado: no se puede anular");
		}
		this.estado = EstadoPago.ANULADO;
		this.fechaResolucion = Instant.now();
	}

	/**
	 * Devuelve la plata de un pago ya cobrado. Solo un PAGADO se reembolsa; el pago queda
	 * REEMBOLSADO para siempre (no vuelve a PAGADO). referencia: id del reembolso en la pasarela.
	 */
	public void reembolsar(String motivo, String referencia) {
		if (this.estado != EstadoPago.PAGADO) {
			throw new IllegalStateException("solo se reembolsa un pago PAGADO: el " + id + " esta " + estado);
		}
		this.estado = EstadoPago.REEMBOLSADO;
		this.motivoReembolso = motivo;
		this.referenciaReembolso = referencia;
		this.fechaReembolso = Instant.now();
	}

	public void asociarSuscripcion(SuscripcionUsuario suscripcion) {
		this.suscripcion = suscripcion;
	}

	/** Corrige el importe de un cobro pendiente (ej. soporte acorto el viaje y bajo el exceso). */
	public void ajustarMonto(BigDecimal nuevoMonto) {
		if (this.estado != EstadoPago.PENDIENTE) {
			throw new IllegalStateException("solo se ajusta el monto de un pago PENDIENTE");
		}
		this.monto = nuevoMonto;
	}

	/** Devuelve la referencia externa, generandola la primera vez. */
	public String asegurarReferenciaExterna() {
		if (this.referenciaExterna == null) {
			this.referenciaExterna = "PB-" + id + "-" + UUID.randomUUID();
		}
		return this.referenciaExterna;
	}

	public void asociarPreferencia(String preferenciaId) {
		this.preferenciaId = preferenciaId;
	}

	public Long getId() {
		return id;
	}

	public SuscripcionUsuario getSuscripcion() {
		return suscripcion;
	}

	public Instant getFechaReembolso() {
		return fechaReembolso;
	}

	public String getMotivoReembolso() {
		return motivoReembolso;
	}

	public String getReferenciaReembolso() {
		return referenciaReembolso;
	}

	public String getReferenciaExterna() {
		return referenciaExterna;
	}

	public String getPreferenciaId() {
		return preferenciaId;
	}

	public Usuario getUsuario() {
		return usuario;
	}

	public Viaje getViaje() {
		return viaje;
	}

	public Membresia getMembresia() {
		return membresia;
	}

	public ConceptoPago getConcepto() {
		return concepto;
	}

	public BigDecimal getMonto() {
		return monto;
	}

	public EstadoPago getEstado() {
		return estado;
	}

	public Instant getFechaCreacion() {
		return fechaCreacion;
	}

	public Instant getFechaResolucion() {
		return fechaResolucion;
	}

	public String getReferenciaPasarela() {
		return referenciaPasarela;
	}
}
