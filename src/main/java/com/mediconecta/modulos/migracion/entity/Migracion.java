package com.mediconecta.modulos.migracion.entity;

import java.time.Instant;
import java.util.Map;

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

import com.mediconecta.modulos.migracion.dto.ModuloMigracion;
import com.mediconecta.modulos.usuario.entity.Usuario;


/**
 * Registro de auditoria de cada ejecucion del Migration Manager: quien, cuando, que
 * archivo y cuanto creo.
 *
 * NO guarda el contenido del archivo: trae emails, DNIs y hashes de clave de personas
 * que no son usuarios de este sistema todavia (Ley 25.326). El SHA-256 alcanza para
 * reconocer el archivo y para no ejecutarlo dos veces.
 */
@Entity
@Table(name = "migracion", indexes = @Index(name = "ix_migracion_sha256", columnList = "sha256"))
public class Migracion {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "superadmin_id", nullable = false)
	private Usuario superadmin;

	@Column(nullable = false)
	private Instant fecha;

	/** El nombre con el que se subio. Lo pone el navegador: solo para mostrar. */
	@Column(name = "nombre_archivo", length = 255)
	private String nombreArchivo;

	/** Hex en minusculas: 64 caracteres. */
	@Column(nullable = false, length = 64)
	private String sha256;

	@Column(length = 150)
	private String empresa;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private EstadoMigracion estado;

	@Column(name = "planes_creados", nullable = false)
	private int planesCreados;

	@Column(name = "estaciones_creadas", nullable = false)
	private int estacionesCreadas;

	@Column(name = "bicicletas_creadas", nullable = false)
	private int bicicletasCreadas;

	@Column(name = "usuarios_creados", nullable = false)
	private int usuariosCreados;

	/** Por que fallo. Mensaje propio, nunca el de la excepcion: el de la base trae los valores. */
	@Column(name = "motivo_fallo", length = 255)
	private String motivoFallo;

	protected Migracion() {
	}

	private Migracion(Usuario superadmin, String nombreArchivo, String sha256, String empresa,
			EstadoMigracion estado) {
		this.superadmin = superadmin;
		this.fecha = Instant.now();
		this.nombreArchivo = recortar(nombreArchivo, 255);
		this.sha256 = sha256;
		this.empresa = recortar(empresa, 150);
		this.estado = estado;
	}

	public static Migracion exitosa(Usuario superadmin, String nombreArchivo, String sha256, String empresa,
			Map<ModuloMigracion, Integer> creados) {
		Migracion migracion = new Migracion(superadmin, nombreArchivo, sha256, empresa, EstadoMigracion.EXITOSA);
		migracion.planesCreados = creados.getOrDefault(ModuloMigracion.PLANES, 0);
		migracion.estacionesCreadas = creados.getOrDefault(ModuloMigracion.ESTACIONES, 0);
		migracion.bicicletasCreadas = creados.getOrDefault(ModuloMigracion.BICICLETAS, 0);
		migracion.usuariosCreados = creados.getOrDefault(ModuloMigracion.USUARIOS, 0);
		return migracion;
	}

	/** Los conteos quedan en 0: la transaccion se revirtio y no se creo nada. */
	public static Migracion fallida(Usuario superadmin, String nombreArchivo, String sha256, String empresa,
			String motivo) {
		Migracion migracion = new Migracion(superadmin, nombreArchivo, sha256, empresa, EstadoMigracion.FALLIDA);
		migracion.motivoFallo = recortar(motivo, 255);
		return migracion;
	}

	private static String recortar(String valor, int largo) {
		return valor == null || valor.length() <= largo ? valor : valor.substring(0, largo);
	}

	public Long getId() {
		return id;
	}

	public Usuario getSuperadmin() {
		return superadmin;
	}

	public Instant getFecha() {
		return fecha;
	}

	public String getNombreArchivo() {
		return nombreArchivo;
	}

	public String getSha256() {
		return sha256;
	}

	public String getEmpresa() {
		return empresa;
	}

	public EstadoMigracion getEstado() {
		return estado;
	}

	public int getPlanesCreados() {
		return planesCreados;
	}

	public int getEstacionesCreadas() {
		return estacionesCreadas;
	}

	public int getBicicletasCreadas() {
		return bicicletasCreadas;
	}

	public int getUsuariosCreados() {
		return usuariosCreados;
	}

	public String getMotivoFallo() {
		return motivoFallo;
	}
}
