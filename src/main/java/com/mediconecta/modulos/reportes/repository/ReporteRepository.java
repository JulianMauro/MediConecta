package com.mediconecta.modulos.reportes.repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Repository;

import com.mediconecta.modulos.estacion.entity.EstadoDock;
import com.mediconecta.modulos.flota.entity.EstadoBicicleta;
import com.mediconecta.modulos.membresia.entity.EstadoSuscripcion;
import com.mediconecta.modulos.pago.entity.ConceptoPago;
import com.mediconecta.modulos.pago.entity.EstadoPago;
import com.mediconecta.modulos.reportes.dto.ViajeFila;
import com.mediconecta.modulos.tickets.entity.EstadoTicket;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/**
 * Consultas de solo lectura que cruzan los modulos. Lee las entidades de los demas modulos
 * directo (acoplamiento por datos, ver MODULOS.md): se acepta porque no escribe nada y no
 * saltea ninguna regla de negocio.
 *
 * <p>Son conteos y agregaciones en JPQL portable; el agrupado por dia u hora se hace en Java.
 */
@Repository
public class ReporteRepository {

	/** Una estacion activa con la cantidad de anclajes en cada estado. */
	public record OcupacionEstacion(Long id, String nombre, long ocupados, long libres, long fueraServicio) {
	}

	/** Cantidad de elementos y fecha del mas viejo (null si no hay ninguno). */
	public record ConteoConMasViejo(long cantidad, Instant masViejo) {
	}

	public record PagosPendientes(long cantidad, BigDecimal monto, Instant masViejo) {
	}

	@PersistenceContext
	private EntityManager em;

	// ---------- "ahora" ----------

	public long viajesEnCurso() {
		return em.createQuery("select count(v) from Viaje v where v.fechaFin is null", Long.class).getSingleResult();
	}

	public Map<EstadoBicicleta, Long> bicicletasPorEstado() {
		Map<EstadoBicicleta, Long> mapa = new EnumMap<>(EstadoBicicleta.class);
		for (EstadoBicicleta e : EstadoBicicleta.values()) {
			mapa.put(e, 0L);
		}
		for (Object[] fila : em
				.createQuery("select b.estado, count(b) from Bicicleta b group by b.estado", Object[].class)
				.getResultList()) {
			mapa.put((EstadoBicicleta) fila[0], ((Number) fila[1]).longValue());
		}
		return mapa;
	}

	/** Docks de estaciones activas por estado: los de una estacion dada de baja no cuentan. */
	public Map<EstadoDock, Long> docksPorEstado() {
		Map<EstadoDock, Long> mapa = new EnumMap<>(EstadoDock.class);
		for (EstadoDock e : EstadoDock.values()) {
			mapa.put(e, 0L);
		}
		for (Object[] fila : em.createQuery(
				"select a.estado, count(a) from Anclaje a where a.estacion.activa = true group by a.estado",
				Object[].class).getResultList()) {
			mapa.put((EstadoDock) fila[0], ((Number) fila[1]).longValue());
		}
		return mapa;
	}

	/** Vigente = ACTIVA y todavia no vencida: nada pasa las suscripciones a VENCIDA, el estado solo no alcanza. */
	public long suscripcionesVigentes(Instant ahora) {
		return em.createQuery(
				"select count(s) from SuscripcionUsuario s where s.estado = :estado and s.fechaFin > :ahora", Long.class)
				.setParameter("estado", EstadoSuscripcion.ACTIVA)
				.setParameter("ahora", ahora)
				.getSingleResult();
	}

	public ConteoConMasViejo ticketsAbiertos() {
		Object[] fila = em.createQuery(
				"select count(t), min(t.fechaCreacion) from Ticket t where t.estado = :estado", Object[].class)
				.setParameter("estado", EstadoTicket.ABIERTO)
				.getSingleResult();
		return new ConteoConMasViejo(((Number) fila[0]).longValue(), (Instant) fila[1]);
	}

	public PagosPendientes pagosPendientes() {
		Object[] fila = em.createQuery(
				"select count(p), coalesce(sum(p.monto), 0), min(p.fechaCreacion) from Pago p where p.estado = :estado",
				Object[].class)
				.setParameter("estado", EstadoPago.PENDIENTE)
				.getSingleResult();
		return new PagosPendientes(((Number) fila[0]).longValue(), new BigDecimal(fila[1].toString()),
				(Instant) fila[2]);
	}

	public long cuentasBloqueadas() {
		return em.createQuery("select count(b) from BloqueoCuenta b where b.activo = true", Long.class)
				.getSingleResult();
	}

	// ---------- hoy contra ayer ----------

	public long viajesIniciados(Instant desde, Instant hasta) {
		return entre("select count(v) from Viaje v where v.fechaInicio >= :desde and v.fechaInicio < :hasta", desde,
				hasta);
	}

	public long usuariosNuevos(Instant desde, Instant hasta) {
		return entre("select count(u) from Usuario u where u.fechaCreacion >= :desde and u.fechaCreacion < :hasta",
				desde, hasta);
	}

	public long suscripcionesNuevas(Instant desde, Instant hasta) {
		return entre(
				"select count(s) from SuscripcionUsuario s where s.fechaInicio >= :desde and s.fechaInicio < :hasta",
				desde, hasta);
	}

	public long ticketsCreados(Instant desde, Instant hasta) {
		return entre("select count(t) from Ticket t where t.fechaCreacion >= :desde and t.fechaCreacion < :hasta",
				desde, hasta);
	}

	/** Un pago se cobra cuando la pasarela lo aprueba (fechaResolucion), no cuando se crea. */
	public BigDecimal recaudacion(ConceptoPago concepto, Instant desde, Instant hasta) {
		Object suma = em.createQuery(
				"select coalesce(sum(p.monto), 0) from Pago p where p.estado = :estado and p.concepto = :concepto "
						+ "and p.fechaResolucion >= :desde and p.fechaResolucion < :hasta")
				.setParameter("estado", EstadoPago.PAGADO)
				.setParameter("concepto", concepto)
				.setParameter("desde", desde)
				.setParameter("hasta", hasta)
				.getSingleResult();
		return new BigDecimal(suma.toString());
	}

	// ---------- alertas ----------

	public ConteoConMasViejo viajesAbiertosAntesDe(Instant limite) {
		return conMasViejo("select count(v), min(v.fechaInicio) from Viaje v "
				+ "where v.fechaFin is null and v.fechaInicio < :limite", null, limite);
	}

	public List<OcupacionEstacion> ocupacionPorEstacion() {
		return em.createQuery("""
				select e.id, e.nombre,
				       sum(case when a.estado = :ocupado then 1 else 0 end),
				       sum(case when a.estado = :libre then 1 else 0 end),
				       sum(case when a.estado = :fuera then 1 else 0 end)
				from Anclaje a join a.estacion e
				where e.activa = true
				group by e.id, e.nombre
				order by e.nombre
				""", Object[].class)
				.setParameter("ocupado", EstadoDock.OCUPADO)
				.setParameter("libre", EstadoDock.LIBRE)
				.setParameter("fuera", EstadoDock.FUERA_SERVICIO)
				.getResultList().stream()
				.map(f -> new OcupacionEstacion((Long) f[0], (String) f[1], ((Number) f[2]).longValue(),
						((Number) f[3]).longValue(), ((Number) f[4]).longValue()))
				.toList();
	}

	public ConteoConMasViejo ticketsAbiertosAntesDe(Instant limite) {
		return conMasViejo("select count(t), min(t.fechaCreacion) from Ticket t "
				+ "where t.estado = :estado and t.fechaCreacion < :limite", EstadoTicket.ABIERTO, limite);
	}

	public ConteoConMasViejo pagosPendientesAntesDe(Instant limite) {
		return conMasViejo("select count(p), min(p.fechaCreacion) from Pago p "
				+ "where p.estado = :estado and p.fechaCreacion < :limite", EstadoPago.PENDIENTE, limite);
	}

	/** EN_VIAJE sin un viaje abierto, o DISPONIBLE que no esta ni en un anclaje ni en un almacen. */
	public long bicicletasInconsistentes() {
		return em.createQuery("""
				select count(b) from Bicicleta b
				where (b.estado = :enViaje and not exists
				          (select 1 from Viaje v where v.bicicleta = b and v.fechaFin is null))
				   or (b.estado = :disponible and b.anclaje is null and b.almacen is null)
				""", Long.class)
				.setParameter("enViaje", EstadoBicicleta.EN_VIAJE)
				.setParameter("disponible", EstadoBicicleta.DISPONIBLE)
				.getSingleResult();
	}

	public long suscripcionesPorVencer(Instant desde, Instant hasta) {
		return em.createQuery("select count(s) from SuscripcionUsuario s where s.estado = :estado "
				+ "and s.fechaFin > :desde and s.fechaFin <= :hasta", Long.class)
				.setParameter("estado", EstadoSuscripcion.ACTIVA)
				.setParameter("desde", desde)
				.setParameter("hasta", hasta)
				.getSingleResult();
	}

	// ---------- series ----------

	/** Fotos horarias de usuarios en viaje (RegistroUsuariosActivos), de la mas vieja a la mas nueva. */
	public List<Object[]> usuariosEnViajeDesde(Instant desde) {
		return em.createQuery("select r.timestamp, r.cantidad from RegistroUsuariosActivos r "
				+ "where r.timestamp >= :desde order by r.timestamp", Object[].class)
				.setParameter("desde", desde)
				.getResultList();
	}

	public List<Object[]> usuariosEnViajeEntre(Instant desde, Instant hasta) {
		return em.createQuery("select r.timestamp, r.cantidad from RegistroUsuariosActivos r "
				+ "where r.timestamp >= :desde and r.timestamp < :hasta order by r.timestamp", Object[].class)
				.setParameter("desde", desde)
				.setParameter("hasta", hasta)
				.getResultList();
	}

	/**
	 * Viajes que empezaron en el rango. Todos los joins al destino son left: un viaje en curso no
	 * tiene destino y con un join comun desapareceria del reporte.
	 */
	public List<ViajeFila> viajesEntre(Instant desde, Instant hasta, boolean incluirPrueba) {
		return em.createQuery("""
				select new com.mediconecta.modulos.reportes.dto.ViajeFila(
				    v.id, v.fechaInicio, v.fechaFin, v.excedioTiempo, v.excesoCondonado,
				    eo.id, eo.nombre, ed.id, ed.nombre, m.id, m.nombre, b.id, v.usuario.id)
				from Viaje v
				join v.anclajeOrigen ao join ao.estacion eo
				left join v.anclajeDestino ad left join ad.estacion ed
				join v.membresia m join v.bicicleta b
				where v.fechaInicio >= :desde and v.fechaInicio < :hasta
				  and (:incluirPrueba = true or v.usuario.esPrueba = false)
				order by v.fechaInicio
				""", ViajeFila.class)
				.setParameter("desde", desde)
				.setParameter("hasta", hasta)
				.setParameter("incluirPrueba", incluirPrueba)
				.getResultList();
	}

	// ---------- helpers ----------

	private long entre(String jpql, Instant desde, Instant hasta) {
		return em.createQuery(jpql, Long.class)
				.setParameter("desde", desde)
				.setParameter("hasta", hasta)
				.getSingleResult();
	}

	private ConteoConMasViejo conMasViejo(String jpql, Object estado, Instant limite) {
		var q = em.createQuery(jpql, Object[].class).setParameter("limite", limite);
		if (estado != null) {
			q.setParameter("estado", estado);
		}
		Object[] fila = q.getSingleResult();
		return new ConteoConMasViejo(((Number) fila[0]).longValue(), (Instant) fila[1]);
	}
}
