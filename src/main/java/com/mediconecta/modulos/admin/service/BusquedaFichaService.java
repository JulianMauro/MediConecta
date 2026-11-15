package com.mediconecta.modulos.admin.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.mediconecta.modulos.admin.dto.AdminDto.BloqueoFicha;
import com.mediconecta.modulos.admin.dto.AdminDto.BusquedaResponse;
import com.mediconecta.modulos.admin.dto.AdminDto.FichaBicicletaResponse;
import com.mediconecta.modulos.admin.dto.AdminDto.FichaUsuarioResponse;
import com.mediconecta.modulos.admin.dto.AdminDto.ResultadoBusqueda;
import com.mediconecta.modulos.admin.dto.AdminDto.StrikeFicha;
import com.mediconecta.modulos.admin.dto.AdminDto.SuscripcionAdminResponse;
import com.mediconecta.modulos.admin.dto.AdminDto.TicketFicha;
import com.mediconecta.modulos.admin.dto.AdminDto.TotalesUsuario;
import com.mediconecta.modulos.admin.dto.AdminDto.UsuarioFicha;
import com.mediconecta.modulos.almacen.repository.AlmacenRepository;
import com.mediconecta.modulos.auditoria.dto.RegistroAuditoriaResponse;
import com.mediconecta.modulos.auditoria.repository.RegistroAuditoriaRepository;
import com.mediconecta.modulos.cupon.repository.CuponRepository;
import com.mediconecta.modulos.estacion.repository.EstacionRepository;
import com.mediconecta.modulos.flota.entity.Bicicleta;
import com.mediconecta.modulos.flota.repository.BicicletaRepository;
import com.mediconecta.modulos.mantenimiento.dto.OrdenReparacionResponse;
import com.mediconecta.modulos.mantenimiento.repository.OrdenReparacionRepository;
import com.mediconecta.modulos.membresia.entity.EstadoSuscripcion;
import com.mediconecta.modulos.membresia.repository.MembresiaRepository;
import com.mediconecta.modulos.membresia.repository.SuscripcionUsuarioRepository;
import com.mediconecta.modulos.pago.dto.PagoAdminDto.PagoAdminResponse;
import com.mediconecta.modulos.pago.entity.EstadoPago;
import com.mediconecta.modulos.pago.entity.Pago;
import com.mediconecta.modulos.pago.repository.PagoRepository;
import com.mediconecta.modulos.strike.entity.EstadoStrike;
import com.mediconecta.modulos.strike.repository.StrikeRepository;
import com.mediconecta.modulos.tickets.entity.EstadoTicket;
import com.mediconecta.modulos.tickets.repository.TicketRepository;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.modulos.usuario.repository.BloqueoCuentaRepository;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;
import com.mediconecta.modulos.viaje.repository.ViajeRepository;

/** Buscador global del panel y las fichas 360 (todo lo que se sabe de un usuario o de una bici, en un lugar). */
@Service
public class BusquedaFichaService {

	private final UsuarioRepository usuarioRepository;
	private final BicicletaRepository bicicletaRepository;
	private final EstacionRepository estacionRepository;
	private final AlmacenRepository almacenRepository;
	private final PagoRepository pagoRepository;
	private final ViajeRepository viajeRepository;
	private final CuponRepository cuponRepository;
	private final MembresiaRepository membresiaRepository;
	private final SuscripcionUsuarioRepository suscripcionRepository;
	private final BloqueoCuentaRepository bloqueoRepository;
	private final StrikeRepository strikeRepository;
	private final TicketRepository ticketRepository;
	private final OrdenReparacionRepository ordenRepository;
	private final RegistroAuditoriaRepository auditoriaRepository;

	public BusquedaFichaService(UsuarioRepository usuarioRepository, BicicletaRepository bicicletaRepository,
			EstacionRepository estacionRepository, AlmacenRepository almacenRepository, PagoRepository pagoRepository,
			ViajeRepository viajeRepository, CuponRepository cuponRepository, MembresiaRepository membresiaRepository,
			SuscripcionUsuarioRepository suscripcionRepository, BloqueoCuentaRepository bloqueoRepository,
			StrikeRepository strikeRepository, TicketRepository ticketRepository,
			OrdenReparacionRepository ordenRepository, RegistroAuditoriaRepository auditoriaRepository) {
		this.usuarioRepository = usuarioRepository;
		this.bicicletaRepository = bicicletaRepository;
		this.estacionRepository = estacionRepository;
		this.almacenRepository = almacenRepository;
		this.pagoRepository = pagoRepository;
		this.viajeRepository = viajeRepository;
		this.cuponRepository = cuponRepository;
		this.membresiaRepository = membresiaRepository;
		this.suscripcionRepository = suscripcionRepository;
		this.bloqueoRepository = bloqueoRepository;
		this.strikeRepository = strikeRepository;
		this.ticketRepository = ticketRepository;
		this.ordenRepository = ordenRepository;
		this.auditoriaRepository = auditoriaRepository;
	}

	// ------------------------------------------------------------------ buscador

	@Transactional(readOnly = true)
	public BusquedaResponse buscar(String texto) {
		String q = texto == null ? "" : texto.trim();
		if (q.length() < 2) {
			return new BusquedaResponse(q, List.of());
		}
		List<ResultadoBusqueda> r = new ArrayList<>();

		usuarioRepository
				.findTop8ByEmailContainingIgnoreCaseOrNombreContainingIgnoreCaseOrApellidoContainingIgnoreCaseOrDniContaining(
						q, q, q, q)
				.forEach(u -> r.add(new ResultadoBusqueda("USUARIO", u.getId(), u.getNombre() + " " + u.getApellido(),
						u.getEmail() + " · " + u.getRol(), "/admin/usuarios/" + u.getId())));
		bicicletaRepository.findTop8ByCodigoContainingIgnoreCase(q)
				.forEach(b -> r.add(new ResultadoBusqueda("BICICLETA", b.getId(), b.getCodigo(),
						"Bicicleta · " + b.getEstado(), "/admin/bicicletas/" + b.getId())));
		estacionRepository.findTop8ByNombreContainingIgnoreCaseOrDireccionContainingIgnoreCase(q, q)
				.forEach(e -> r.add(new ResultadoBusqueda("ESTACION", e.getId(), e.getNombre(), e.getDireccion(),
						"/admin/estaciones")));
		almacenRepository.findTop5ByNombreContainingIgnoreCaseOrDireccionContainingIgnoreCase(q, q)
				.forEach(a -> r.add(new ResultadoBusqueda("ALMACEN", a.getId(), a.getNombre(), a.getDireccion(),
						"/admin/almacenes")));
		membresiaRepository.findTop5ByNombreContainingIgnoreCase(q)
				.forEach(m -> r.add(new ResultadoBusqueda("PLAN", m.getId(), m.getNombre(), "Plan · $" + m.getPrecio(),
						"/admin/membresias")));
		cuponRepository.findTop5ByCodigoContainingIgnoreCase(q)
				.forEach(c -> r.add(new ResultadoBusqueda("CUPON", c.getId(), c.getCodigo(), "Cupón", "/admin/cupones")));

		Long numero = numeroONull(q);
		if (numero != null) {
			pagoRepository.findById(numero).ifPresent(p -> r.add(new ResultadoBusqueda("PAGO", p.getId(),
					"Pago #" + p.getId(), p.getUsuario().getEmail() + " · $" + p.getMonto() + " · " + p.getEstado(),
					"/admin/pagos?q=" + p.getId())));
			viajeRepository.findById(numero).ifPresent(v -> r.add(new ResultadoBusqueda("VIAJE", v.getId(),
					"Viaje #" + v.getId(), v.getUsuario().getEmail() + " · bici " + v.getBicicleta().getCodigo(),
					"/admin/datos?tab=viajes&q=" + v.getId())));
		}
		pagoRepository.findTop5ByReferenciaPasarelaContainingIgnoreCaseOrReferenciaExternaContainingIgnoreCase(q, q)
				.forEach(p -> r.add(new ResultadoBusqueda("PAGO", p.getId(), "Pago #" + p.getId(),
						"Ref. " + (p.getReferenciaPasarela() != null ? p.getReferenciaPasarela() : p.getReferenciaExterna()),
						"/admin/pagos?q=" + p.getId())));
		return new BusquedaResponse(q, r);
	}

	// ------------------------------------------------------------------ ficha de usuario

	@Transactional(readOnly = true)
	public FichaUsuarioResponse fichaUsuario(Long id) {
		Usuario u = usuarioRepository.findById(id)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "usuario no encontrado"));
		Instant ahora = Instant.now();

		List<SuscripcionAdminResponse> suscripciones = suscripcionRepository.findByUsuarioId(id).stream()
				.sorted(Comparator.comparing(com.mediconecta.modulos.membresia.entity.SuscripcionUsuario::getFechaInicio).reversed())
				.map(DatosAdminService::aSuscripcion)
				.toList();
		SuscripcionAdminResponse vigente = suscripciones.stream().filter(s -> s.vigente()).findFirst().orElse(null);

		BloqueoFicha bloqueo = bloqueoRepository.findByUsuarioIdAndActivoTrue(id)
				.map(b -> new BloqueoFicha(b.getFechaBloqueo(), b.getMotivo())).orElse(null);

		var strikes = strikeRepository.findByUsuarioIdOrderByFechaGeneracionDesc(id);
		List<StrikeFicha> strikesFicha = strikes.stream()
				.map(s -> new StrikeFicha(s.getId(), s.getViaje().getId(), s.getEstado().name(), s.getFechaGeneracion(),
						s.getPago() != null ? s.getPago().getMonto() : null,
						s.getPago() != null ? s.getPago().getId() : null))
				.toList();

		var pagos = pagoRepository.findByUsuarioIdOrderByFechaCreacionDesc(id);
		BigDecimal totalPagado = pagos.stream().filter(p -> p.getEstado() == EstadoPago.PAGADO).map(Pago::getMonto)
				.reduce(BigDecimal.ZERO, BigDecimal::add);

		var tickets = ticketRepository.findByUsuarioIdOrderByFechaCreacionDesc(id);
		long abiertos = tickets.stream().filter(t -> t.getEstado() != EstadoTicket.RESUELTO).count();

		TotalesUsuario totales = new TotalesUsuario(viajeRepository.countByUsuarioId(id), totalPagado,
				strikes.stream().filter(s -> s.getEstado() == EstadoStrike.ACTIVO).count(), abiertos);

		return new FichaUsuarioResponse(
				new UsuarioFicha(u.getId(), u.getNombre(), u.getApellido(), u.getEmail(), u.getDni(), u.getTelefono(),
						u.getRol(), u.isActivo(), u.isEsPrueba(), u.getFechaCreacion()),
				vigente, bloqueo, totales, suscripciones, strikesFicha,
				viajeRepository.findTop15ByUsuarioIdOrderByFechaInicioDesc(id).stream().map(DatosAdminService::aViaje).toList(),
				pagos.stream().limit(15).map(PagoAdminResponse::desde).toList(),
				tickets.stream().limit(15)
						.map(t -> new TicketFicha(t.getId(), t.getCategoria().name(), t.getEstado().name(),
								t.getFechaCreacion(), t.getMotivo()))
						.toList(),
				auditoriaDe("USUARIO", id));
	}

	// ------------------------------------------------------------------ ficha de bici

	@Transactional(readOnly = true)
	public FichaBicicletaResponse fichaBicicleta(Long id) {
		Bicicleta b = bicicletaRepository.findById(id)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "bicicleta no encontrada"));
		String ubicacion = b.getAnclaje() != null
				? "Dock " + b.getAnclaje().getNumero() + " de " + b.getAnclaje().getEstacion().getNombre()
				: b.getAlmacen() != null ? "Almacén " + b.getAlmacen().getNombre() : "En la calle (en viaje)";
		return new FichaBicicletaResponse(b.getId(), b.getCodigo(), b.getEstado(), ubicacion, b.getUbicacionDesde(),
				viajeRepository.countByBicicletaId(id),
				viajeRepository.findTop15ByBicicletaIdOrderByFechaInicioDesc(id).stream().map(DatosAdminService::aViaje).toList(),
				ordenRepository.findByBicicletaIdOrderByFechaAperturaDesc(id).stream().map(OrdenReparacionResponse::desde).toList(),
				auditoriaDe("BICICLETA", id));
	}

	private List<RegistroAuditoriaResponse> auditoriaDe(String entidad, Long id) {
		return auditoriaRepository.buscar(entidad, null, id, null, PageRequest.of(0, 20)).map(RegistroAuditoriaResponse::desde)
				.getContent();
	}

	private static Long numeroONull(String q) {
		try {
			return Long.parseLong(q);
		} catch (NumberFormatException e) {
			return null;
		}
	}

	/** Solo para no importar el enum en los controladores. */
	static EstadoSuscripcion activa() {
		return EstadoSuscripcion.ACTIVA;
	}
}
