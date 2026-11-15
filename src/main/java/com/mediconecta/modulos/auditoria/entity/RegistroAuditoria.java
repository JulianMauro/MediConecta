package com.mediconecta.modulos.auditoria.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/**
 * Registro de lo que hizo un admin desde el panel: quien, que, sobre que y por que. Se escribe
 * una vez y no cambia. A diferencia de AccionSoporte (que cuelga de un ticket), este log cubre
 * tambien las acciones directas y los ABM del panel, que no pasan por ningun ticket.
 *
 * El email del admin se copia en vez de referenciar al usuario: si la cuenta se desactiva o
 * se renombra, el registro tiene que seguir diciendo quien fue en ese momento.
 */
@Entity
@Table(name = "auditoria", indexes = {
		@Index(name = "idx_auditoria_fecha", columnList = "fecha"),
		@Index(name = "idx_auditoria_entidad", columnList = "entidad, entidad_id") })
public class RegistroAuditoria {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "admin_id")
	private Long adminId;

	@Column(name = "admin_email", length = 150)
	private String adminEmail;

	/** Verbo en mayusculas con guion bajo: ABRIR_ORDEN, EDITAR_PLAN, CERRAR_VIAJE... */
	@Column(nullable = false, length = 40)
	private String accion;

	/** Tipo de objeto afectado: BICICLETA, PLAN, PAGO, USUARIO... */
	@Column(nullable = false, length = 30)
	private String entidad;

	@Column(name = "entidad_id")
	private Long entidadId;

	@Column(nullable = false, length = 600)
	private String detalle;

	@Column(length = 300)
	private String motivo;

	@Column(nullable = false)
	private Instant fecha;

	protected RegistroAuditoria() {
	}

	public RegistroAuditoria(Long adminId, String adminEmail, String accion, String entidad, Long entidadId,
			String detalle, String motivo) {
		this.adminId = adminId;
		this.adminEmail = adminEmail;
		this.accion = accion;
		this.entidad = entidad;
		this.entidadId = entidadId;
		this.detalle = recortar(detalle, 600);
		this.motivo = recortar(motivo, 300);
		this.fecha = Instant.now();
	}

	private static String recortar(String texto, int max) {
		if (texto == null) {
			return null;
		}
		return texto.length() <= max ? texto : texto.substring(0, max - 3) + "...";
	}

	public Long getId() {
		return id;
	}

	public Long getAdminId() {
		return adminId;
	}

	public String getAdminEmail() {
		return adminEmail;
	}

	public String getAccion() {
		return accion;
	}

	public String getEntidad() {
		return entidad;
	}

	public Long getEntidadId() {
		return entidadId;
	}

	public String getDetalle() {
		return detalle;
	}

	public String getMotivo() {
		return motivo;
	}

	public Instant getFecha() {
		return fecha;
	}
}
