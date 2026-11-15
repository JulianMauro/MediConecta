package com.mediconecta.modulos.admin.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mediconecta.modulos.admin.dto.AdminDto.SuscripcionAdminResponse;
import com.mediconecta.modulos.admin.dto.AdminDto.ViajeAdminResponse;
import com.mediconecta.modulos.estacion.entity.Anclaje;
import com.mediconecta.modulos.membresia.entity.EstadoSuscripcion;
import com.mediconecta.modulos.membresia.entity.SuscripcionUsuario;
import com.mediconecta.modulos.membresia.repository.SuscripcionUsuarioRepository;
import com.mediconecta.modulos.viaje.entity.Viaje;
import com.mediconecta.modulos.viaje.repository.ViajeRepository;

import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;

/** Las tablas globales de Viajes y Suscripciones del panel (la de Pagos vive en PagoAdminService). */
@Service
public class DatosAdminService {

	private final ViajeRepository viajeRepository;
	private final SuscripcionUsuarioRepository suscripcionRepository;

	public DatosAdminService(ViajeRepository viajeRepository, SuscripcionUsuarioRepository suscripcionRepository) {
		this.viajeRepository = viajeRepository;
		this.suscripcionRepository = suscripcionRepository;
	}

	/**
	 * enCurso: true = solo abiertos, false = solo cerrados, null = todos.
	 * excedio: true = solo los que se pasaron del tiempo.
	 */
	@Transactional(readOnly = true)
	public Page<ViajeAdminResponse> viajes(Boolean enCurso, Boolean excedio, String q, Instant desde, Instant hasta,
			int pagina, int tamano) {
		Specification<Viaje> spec = (raiz, query, cb) -> {
			if (query.getResultType() != Long.class && query.getResultType() != long.class) {
				raiz.fetch("usuario", JoinType.INNER);
				raiz.fetch("bicicleta", JoinType.INNER);
			}
			List<Predicate> filtros = new ArrayList<>();
			if (enCurso != null) {
				filtros.add(enCurso ? cb.isNull(raiz.get("fechaFin")) : cb.isNotNull(raiz.get("fechaFin")));
			}
			if (Boolean.TRUE.equals(excedio)) {
				filtros.add(cb.isTrue(raiz.get("excedioTiempo")));
			}
			if (desde != null) {
				filtros.add(cb.greaterThanOrEqualTo(raiz.get("fechaInicio"), desde));
			}
			if (hasta != null) {
				filtros.add(cb.lessThan(raiz.get("fechaInicio"), hasta));
			}
			if (q != null && !q.isBlank()) {
				String patron = "%" + q.trim().toLowerCase() + "%";
				List<Predicate> alguno = new ArrayList<>();
				alguno.add(cb.like(cb.lower(raiz.join("usuario").get("email")), patron));
				alguno.add(cb.like(cb.lower(raiz.join("bicicleta").get("codigo")), patron));
				try {
					alguno.add(cb.equal(raiz.get("id"), Long.parseLong(q.trim())));
				} catch (NumberFormatException ignorado) {
					// no es un numero: se busca solo por texto
				}
				filtros.add(cb.or(alguno.toArray(new Predicate[0])));
			}
			return cb.and(filtros.toArray(new Predicate[0]));
		};
		return viajeRepository.findAll(spec, pagina(pagina, tamano, "fechaInicio")).map(DatosAdminService::aViaje);
	}

	@Transactional(readOnly = true)
	public Page<SuscripcionAdminResponse> suscripciones(EstadoSuscripcion estado, String q, int pagina, int tamano) {
		Specification<SuscripcionUsuario> spec = (raiz, query, cb) -> {
			if (query.getResultType() != Long.class && query.getResultType() != long.class) {
				raiz.fetch("usuario", JoinType.INNER);
				raiz.fetch("membresia", JoinType.INNER);
			}
			List<Predicate> filtros = new ArrayList<>();
			if (estado != null) {
				filtros.add(cb.equal(raiz.get("estado"), estado));
			}
			if (q != null && !q.isBlank()) {
				String patron = "%" + q.trim().toLowerCase() + "%";
				filtros.add(cb.or(cb.like(cb.lower(raiz.join("usuario").get("email")), patron),
						cb.like(cb.lower(raiz.join("membresia").get("nombre")), patron)));
			}
			return cb.and(filtros.toArray(new Predicate[0]));
		};
		return suscripcionRepository.findAll(spec, pagina(pagina, tamano, "fechaInicio"))
				.map(DatosAdminService::aSuscripcion);
	}

	private static PageRequest pagina(int pagina, int tamano, String orden) {
		return PageRequest.of(Math.max(pagina, 0), Math.min(Math.max(tamano, 1), 200),
				Sort.by(Sort.Direction.DESC, orden, "id"));
	}

	public static ViajeAdminResponse aViaje(Viaje v) {
		return new ViajeAdminResponse(v.getId(), v.getUsuario().getId(), v.getUsuario().getEmail(),
				v.getBicicleta().getId(), v.getBicicleta().getCodigo(), dock(v.getAnclajeOrigen()),
				v.getFechaFin() == null ? "—" : dock(v.getAnclajeDestino()), v.getMembresia().getNombre(),
				v.getFechaInicio(), v.getFechaFin(), v.duracionMinutos(), v.getFechaFin() == null, v.isExcedioTiempo(),
				v.isExcesoCondonado());
	}

	public static SuscripcionAdminResponse aSuscripcion(SuscripcionUsuario s) {
		boolean vigente = s.getEstado() == EstadoSuscripcion.ACTIVA
				&& (s.getFechaFin() == null || s.getFechaFin().isAfter(Instant.now()));
		return new SuscripcionAdminResponse(s.getId(), s.getUsuario().getId(), s.getUsuario().getEmail(),
				s.getMembresia().getNombre(), s.getFechaInicio(), s.getFechaFin(), s.getEstado(), vigente);
	}

	private static String dock(Anclaje a) {
		return a == null ? "almacén" : a.getEstacion().getNombre() + " · dock " + a.getNumero();
	}
}
