package com.mediconecta.modulos.reportes.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

import org.springframework.stereotype.Repository;

import com.mediconecta.modulos.membresia.entity.EstadoSuscripcion;
import com.mediconecta.modulos.pago.entity.ConceptoPago;
import com.mediconecta.modulos.pago.entity.EstadoPago;
import com.mediconecta.modulos.soporte.entity.TipoAccionSoporte;
import com.mediconecta.modulos.strike.entity.EstadoStrike;
import com.mediconecta.modulos.tickets.entity.CategoriaTicket;
import com.mediconecta.modulos.tickets.entity.EstadoTicket;
import com.mediconecta.modulos.usuario.entity.Rol;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/**
 * Consultas de solo lectura para los reportes comercial, de soporte, de flota y de usuarios.
 * Todas traen proyecciones (Object[] mapeado a records), no entidades.
 *
 * <p>{@code incluirPrueba=false} deja afuera lo que pertenece a cuentas marcadas como de prueba
 * (Usuario.esPrueba), para que los datos de la clase no inflen los numeros.
 */
@Repository
public class ReporteNegocioRepository {

	public record PagoFila(Long id, java.math.BigDecimal monto, ConceptoPago concepto, EstadoPago estado,
			Instant fechaCreacion, Instant fechaResolucion, Long membresiaId, String membresiaNombre, Long usuarioId) {
	}

	public record SuscripcionFila(Long id, Long usuarioId, Long membresiaId, String membresiaNombre, Instant fechaInicio,
			Instant fechaFin, EstadoSuscripcion estado) {
	}

	public record TicketFila(Long id, CategoriaTicket categoria, EstadoTicket estado, Instant fechaCreacion,
			Instant fechaToma, Instant fechaCierre, Long adminId, String adminNombre, Long bicicletaId,
			String bicicletaCodigo) {
	}

	public record AccionFila(TipoAccionSoporte tipo, Long adminId, String adminNombre, Instant fecha) {
	}

	public record StrikeFila(EstadoStrike estado, Instant fechaGeneracion) {
	}

	public record BloqueoFila(Instant fechaBloqueo, Instant fechaDesbloqueo) {
	}

	public record BiciFila(Long id, String codigo, String estado, boolean enAlmacen, Instant ultimoViaje) {
	}

	public record MovimientoFila(Instant fecha, long bicis) {
	}

	public record Conteo(Long id, String etiqueta, long cantidad) {
	}

	public record UsuarioFila(Long id, String nombre, String apellido, String email) {
	}

	@PersistenceContext
	private EntityManager em;

	// ---------- comercial ----------

	/** Pagos que se resolvieron (pagados o rechazados) en el rango: por fechaResolucion, no por creacion. */
	public List<PagoFila> pagosResueltosEntre(Instant desde, Instant hasta, boolean incluirPrueba) {
		return pagos("p.estado in :estados and p.fechaResolucion >= :desde and p.fechaResolucion < :hasta", desde, hasta,
				List.of(EstadoPago.PAGADO, EstadoPago.RECHAZADO), incluirPrueba);
	}

	public List<PagoFila> pagosPendientes(boolean incluirPrueba) {
		return pagos("p.estado in :estados", null, null, List.of(EstadoPago.PENDIENTE), incluirPrueba);
	}

	private List<PagoFila> pagos(String condicion, Instant desde, Instant hasta, Collection<EstadoPago> estados,
			boolean incluirPrueba) {
		var q = em.createQuery("""
				select p.id, p.monto, p.concepto, p.estado, p.fechaCreacion, p.fechaResolucion, m.id, m.nombre, u.id
				from Pago p join p.usuario u left join p.membresia m
				where %s and (:incluirPrueba = true or u.esPrueba = false)
				""".formatted(condicion), Object[].class)
				.setParameter("estados", estados)
				.setParameter("incluirPrueba", incluirPrueba);
		if (desde != null) {
			q.setParameter("desde", desde).setParameter("hasta", hasta);
		}
		return q.getResultList().stream()
				.map(f -> new PagoFila((Long) f[0], (java.math.BigDecimal) f[1], (ConceptoPago) f[2], (EstadoPago) f[3],
						(Instant) f[4], (Instant) f[5], (Long) f[6], (String) f[7], (Long) f[8]))
				.toList();
	}

	public List<SuscripcionFila> suscripcionesIniciadasEntre(Instant desde, Instant hasta, boolean incluirPrueba) {
		return suscripciones("s.fechaInicio >= :desde and s.fechaInicio < :hasta", desde, hasta, incluirPrueba);
	}

	/** Las que vencen en el rango (por fechaFin), sin las canceladas: una cancelacion no es un vencimiento. */
	public List<SuscripcionFila> suscripcionesQueVencenEntre(Instant desde, Instant hasta, boolean incluirPrueba) {
		return suscripciones("s.fechaFin >= :desde and s.fechaFin < :hasta and s.estado <> com.mediconecta.modulos.membresia.entity.EstadoSuscripcion.CANCELADA",
				desde, hasta, incluirPrueba);
	}

	private List<SuscripcionFila> suscripciones(String condicion, Instant desde, Instant hasta, boolean incluirPrueba) {
		return em.createQuery("""
				select s.id, u.id, m.id, m.nombre, s.fechaInicio, s.fechaFin, s.estado
				from SuscripcionUsuario s join s.usuario u join s.membresia m
				where %s and (:incluirPrueba = true or u.esPrueba = false)
				""".formatted(condicion), Object[].class)
				.setParameter("desde", desde)
				.setParameter("hasta", hasta)
				.setParameter("incluirPrueba", incluirPrueba)
				.getResultList().stream()
				.map(f -> new SuscripcionFila((Long) f[0], (Long) f[1], (Long) f[2], (String) f[3], (Instant) f[4],
						(Instant) f[5], (EstadoSuscripcion) f[6]))
				.toList();
	}

	/** Vigentes ahora por plan: ACTIVA y fechaFin futura (el estado solo no alcanza, nada pasa a VENCIDA). */
	public List<Conteo> suscripcionesVigentesPorPlan(Instant ahora, boolean incluirPrueba) {
		return em.createQuery("""
				select m.id, m.nombre, count(s)
				from SuscripcionUsuario s join s.usuario u join s.membresia m
				where s.estado = :activa and s.fechaFin > :ahora and (:incluirPrueba = true or u.esPrueba = false)
				group by m.id, m.nombre order by m.nombre
				""", Object[].class)
				.setParameter("activa", EstadoSuscripcion.ACTIVA)
				.setParameter("ahora", ahora)
				.setParameter("incluirPrueba", incluirPrueba)
				.getResultList().stream()
				.map(f -> new Conteo((Long) f[0], (String) f[1], ((Number) f[2]).longValue()))
				.toList();
	}

	public long usuariosVigentes(Instant ahora, boolean incluirPrueba) {
		return em.createQuery("""
				select count(distinct u.id) from SuscripcionUsuario s join s.usuario u
				where s.estado = :activa and s.fechaFin > :ahora and (:incluirPrueba = true or u.esPrueba = false)
				""", Long.class)
				.setParameter("activa", EstadoSuscripcion.ACTIVA)
				.setParameter("ahora", ahora)
				.setParameter("incluirPrueba", incluirPrueba)
				.getSingleResult();
	}

	public long usuariosRegistradosEntre(Instant desde, Instant hasta, boolean incluirPrueba) {
		return em.createQuery("""
				select count(u) from Usuario u
				where u.fechaCreacion >= :desde and u.fechaCreacion < :hasta
				  and (:incluirPrueba = true or u.esPrueba = false)
				""", Long.class)
				.setParameter("desde", desde)
				.setParameter("hasta", hasta)
				.setParameter("incluirPrueba", incluirPrueba)
				.getSingleResult();
	}

	/** De los registrados en el rango, cuantos tienen al menos un pago de membresia PAGADO. */
	public long registradosConMembresiaPagada(Instant desde, Instant hasta, boolean incluirPrueba) {
		return em.createQuery("""
				select count(distinct u.id) from Pago p join p.usuario u
				where p.estado = :pagado and p.concepto = :concepto
				  and u.fechaCreacion >= :desde and u.fechaCreacion < :hasta
				  and (:incluirPrueba = true or u.esPrueba = false)
				""", Long.class)
				.setParameter("pagado", EstadoPago.PAGADO)
				.setParameter("concepto", ConceptoPago.MEMBRESIA)
				.setParameter("desde", desde)
				.setParameter("hasta", hasta)
				.setParameter("incluirPrueba", incluirPrueba)
				.getSingleResult();
	}

	// ---------- soporte ----------

	/**
	 * Tickets que estuvieron vivos en algun momento del rango: creados antes de que termine y no
	 * cerrados antes de que empiece. Con eso salen los creados, los pendientes de cada dia y los cerrados.
	 */
	public List<TicketFila> ticketsDelRango(Instant desde, Instant hasta, boolean incluirPrueba) {
		return em.createQuery("""
				select t.id, t.categoria, t.estado, t.fechaCreacion, t.fechaToma, t.fechaCierre,
				       a.id, a.nombre, b.id, b.codigo
				from Ticket t join t.usuario u left join t.admin a left join t.viaje v left join v.bicicleta b
				where t.fechaCreacion < :hasta and (t.fechaCierre is null or t.fechaCierre >= :desde)
				  and (:incluirPrueba = true or u.esPrueba = false)
				""", Object[].class)
				.setParameter("desde", desde)
				.setParameter("hasta", hasta)
				.setParameter("incluirPrueba", incluirPrueba)
				.getResultList().stream()
				.map(f -> new TicketFila((Long) f[0], (CategoriaTicket) f[1], (EstadoTicket) f[2], (Instant) f[3],
						(Instant) f[4], (Instant) f[5], (Long) f[6], (String) f[7], (Long) f[8], (String) f[9]))
				.toList();
	}

	public List<AccionFila> accionesEntre(Instant desde, Instant hasta) {
		return em.createQuery("""
				select x.tipo, a.id, a.nombre, x.fecha from AccionSoporte x join x.admin a
				where x.fecha >= :desde and x.fecha < :hasta
				""", Object[].class)
				.setParameter("desde", desde)
				.setParameter("hasta", hasta)
				.getResultList().stream()
				.map(f -> new AccionFila((TipoAccionSoporte) f[0], (Long) f[1], (String) f[2], (Instant) f[3]))
				.toList();
	}

	public List<StrikeFila> strikesEntre(Instant desde, Instant hasta, boolean incluirPrueba) {
		return em.createQuery("""
				select s.estado, s.fechaGeneracion from Strike s join s.usuario u
				where s.fechaGeneracion >= :desde and s.fechaGeneracion < :hasta
				  and (:incluirPrueba = true or u.esPrueba = false)
				""", Object[].class)
				.setParameter("desde", desde)
				.setParameter("hasta", hasta)
				.setParameter("incluirPrueba", incluirPrueba)
				.getResultList().stream()
				.map(f -> new StrikeFila((EstadoStrike) f[0], (Instant) f[1]))
				.toList();
	}

	/** Bloqueos que empezaron o terminaron en el rango. */
	public List<BloqueoFila> bloqueosEntre(Instant desde, Instant hasta, boolean incluirPrueba) {
		return em.createQuery("""
				select b.fechaBloqueo, b.fechaDesbloqueo from BloqueoCuenta b join b.usuario u
				where ((b.fechaBloqueo >= :desde and b.fechaBloqueo < :hasta)
				    or (b.fechaDesbloqueo >= :desde and b.fechaDesbloqueo < :hasta))
				  and (:incluirPrueba = true or u.esPrueba = false)
				""", Object[].class)
				.setParameter("desde", desde)
				.setParameter("hasta", hasta)
				.setParameter("incluirPrueba", incluirPrueba)
				.getResultList().stream()
				.map(f -> new BloqueoFila((Instant) f[0], (Instant) f[1]))
				.toList();
	}

	// ---------- flota ----------

	/** Todas las bicis con la fecha de su ultimo viaje (null si nunca viajo) y si estan en un almacen. */
	public List<BiciFila> bicicletasConUltimoViaje() {
		return em.createQuery("""
				select b.id, b.codigo, b.estado, case when b.almacen is null then false else true end, max(v.fechaInicio)
				from Bicicleta b left join Viaje v on v.bicicleta = b
				group by b.id, b.codigo, b.estado, case when b.almacen is null then false else true end
				order by b.codigo
				""", Object[].class)
				.getResultList().stream()
				.map(f -> new BiciFila((Long) f[0], (String) f[1], f[2].toString(), (Boolean) f[3], (Instant) f[4]))
				.toList();
	}

	public List<MovimientoFila> movimientosEntre(Instant desde, Instant hasta) {
		return em.createQuery("""
				select m.fecha, (select count(i) from MovimientoBiciItem i where i.movimiento = m)
				from MovimientoBicis m where m.fecha >= :desde and m.fecha < :hasta
				""", Object[].class)
				.setParameter("desde", desde)
				.setParameter("hasta", hasta)
				.getResultList().stream()
				.map(f -> new MovimientoFila((Instant) f[0], ((Number) f[1]).longValue()))
				.toList();
	}

	public List<Conteo> stockPorAlmacen() {
		return em.createQuery("""
				select a.id, a.nombre, count(b) from Bicicleta b join b.almacen a
				group by a.id, a.nombre order by a.nombre
				""", Object[].class)
				.getResultList().stream()
				.map(f -> new Conteo((Long) f[0], (String) f[1], ((Number) f[2]).longValue()))
				.toList();
	}

	// ---------- usuarios ----------

	public List<Instant> fechasDeRegistro(Instant desde, Instant hasta, boolean incluirPrueba) {
		return em.createQuery("""
				select u.fechaCreacion from Usuario u
				where u.fechaCreacion >= :desde and u.fechaCreacion < :hasta
				  and (:incluirPrueba = true or u.esPrueba = false)
				""", Instant.class)
				.setParameter("desde", desde)
				.setParameter("hasta", hasta)
				.setParameter("incluirPrueba", incluirPrueba)
				.getResultList();
	}

	public long clientesActivos(boolean incluirPrueba) {
		return em.createQuery("""
				select count(u) from Usuario u
				where u.rol = :cliente and u.activo = true and (:incluirPrueba = true or u.esPrueba = false)
				""", Long.class)
				.setParameter("cliente", Rol.CLIENTE)
				.setParameter("incluirPrueba", incluirPrueba)
				.getSingleResult();
	}

	/** Cantidad de usuarios por rol y estado (activo/inactivo): la etiqueta es "ROL · activo". */
	public List<Conteo> usuariosPorRol(boolean incluirPrueba) {
		return em.createQuery("""
				select u.rol, u.activo, count(u) from Usuario u
				where (:incluirPrueba = true or u.esPrueba = false)
				group by u.rol, u.activo order by u.rol, u.activo desc
				""", Object[].class)
				.setParameter("incluirPrueba", incluirPrueba)
				.getResultList().stream()
				.map(f -> new Conteo(null, f[0] + " · " + (((Boolean) f[1]) ? "activos" : "inactivos"),
						((Number) f[2]).longValue()))
				.toList();
	}

	/** Usuarios con strikes ACTIVO y cuantos tienen. */
	public List<Conteo> usuariosConStrikesActivos(boolean incluirPrueba) {
		return em.createQuery("""
				select u.id, concat(u.nombre, ' ', u.apellido, ' <', u.email, '>'), count(s)
				from Strike s join s.usuario u
				where s.estado = :activo and (:incluirPrueba = true or u.esPrueba = false)
				group by u.id, u.nombre, u.apellido, u.email
				order by count(s) desc, u.apellido
				""", Object[].class)
				.setParameter("activo", EstadoStrike.ACTIVO)
				.setParameter("incluirPrueba", incluirPrueba)
				.getResultList().stream()
				.map(f -> new Conteo((Long) f[0], (String) f[1], ((Number) f[2]).longValue()))
				.toList();
	}

	public List<UsuarioFila> usuariosPorIds(Collection<Long> ids) {
		if (ids.isEmpty()) {
			return List.of();
		}
		return em.createQuery("select u.id, u.nombre, u.apellido, u.email from Usuario u where u.id in :ids",
				Object[].class)
				.setParameter("ids", ids)
				.getResultList().stream()
				.map(f -> new UsuarioFila((Long) f[0], (String) f[1], (String) f[2], (String) f[3]))
				.toList();
	}

	public long accionesFueraServicio(Instant desde, Instant hasta) {
		return em.createQuery("""
				select count(x) from AccionSoporte x
				where x.tipo = :tipo and x.fecha >= :desde and x.fecha < :hasta
				""", Long.class)
				.setParameter("tipo", TipoAccionSoporte.ANCLAJE_FUERA_SERVICIO)
				.setParameter("desde", desde)
				.setParameter("hasta", hasta)
				.getSingleResult();
	}
}
