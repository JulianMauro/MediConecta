package com.mediconecta.modulos.membresia.service;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.mediconecta.modulos.auditoria.service.AuditoriaService;
import com.mediconecta.modulos.membresia.dto.HistorialPrecioResponse;
import com.mediconecta.modulos.membresia.dto.MembresiaRequest;
import com.mediconecta.modulos.membresia.dto.MembresiaResponse;
import com.mediconecta.modulos.membresia.entity.HistorialPrecioMembresia;
import com.mediconecta.modulos.membresia.entity.Membresia;
import com.mediconecta.modulos.membresia.repository.HistorialPrecioMembresiaRepository;
import com.mediconecta.modulos.membresia.repository.MembresiaRepository;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;

@Service
public class MembresiaService {

	private final MembresiaRepository membresiaRepository;
	private final HistorialPrecioMembresiaRepository historialRepository;
	private final UsuarioRepository usuarioRepository;
	private final AuditoriaService auditoriaService;

	public MembresiaService(MembresiaRepository membresiaRepository,
			HistorialPrecioMembresiaRepository historialRepository, UsuarioRepository usuarioRepository,
			AuditoriaService auditoriaService) {
		this.membresiaRepository = membresiaRepository;
		this.historialRepository = historialRepository;
		this.usuarioRepository = usuarioRepository;
		this.auditoriaService = auditoriaService;
	}

	@Transactional
	public MembresiaResponse crear(Long adminId, MembresiaRequest request) {
		Membresia membresia = new Membresia(request.nombre(), request.tipo(), request.tiempoPermitidoMinutos(),
				request.precio(), request.tarifaMinutoExtra(), request.viajesPorDia(), request.tiempoEsperaMinutos());
		membresia.configurarOferta(request.descripcion(), Boolean.TRUE.equals(request.promocional()),
				request.promoHasta());
		membresia = membresiaRepository.save(membresia);

		historialRepository.save(new HistorialPrecioMembresia(membresia, null, membresia.getPrecio(), null,
				membresia.getTarifaMinutoExtra(), emailDe(adminId)));
		auditoriaService.registrar(adminId, "CREAR_PLAN", "PLAN", membresia.getId(),
				"Plan \"" + membresia.getNombre() + "\" a $" + membresia.getPrecio());
		return MembresiaResponse.desde(membresia);
	}

	/** Edita las condiciones del plan. Si cambia el precio o la tarifa extra, queda en el historial de precios. */
	@Transactional
	public MembresiaResponse actualizar(Long adminId, Long id, MembresiaRequest request) {
		Membresia membresia = buscar(id);
		var precioAnterior = membresia.getPrecio();
		var tarifaAnterior = membresia.getTarifaMinutoExtra();
		String nombreAnterior = membresia.getNombre();

		membresia.actualizar(request.nombre(), request.tipo(), request.tiempoPermitidoMinutos(), request.precio(),
				request.tarifaMinutoExtra(), request.viajesPorDia(), request.tiempoEsperaMinutos());
		membresia.configurarOferta(request.descripcion(), Boolean.TRUE.equals(request.promocional()),
				request.promoHasta());

		boolean cambioPrecio = precioAnterior.compareTo(request.precio()) != 0
				|| tarifaAnterior.compareTo(request.tarifaMinutoExtra()) != 0;
		if (cambioPrecio) {
			historialRepository.save(new HistorialPrecioMembresia(membresia, precioAnterior, request.precio(),
					tarifaAnterior, request.tarifaMinutoExtra(), emailDe(adminId)));
		}
		auditoriaService.registrar(adminId, "EDITAR_PLAN", "PLAN", id,
				"Plan \"" + nombreAnterior + "\" editado" + (cambioPrecio
						? ": precio $" + precioAnterior + " → $" + request.precio() + ", minuto extra $"
								+ tarifaAnterior + " → $" + request.tarifaMinutoExtra()
						: ""));
		return MembresiaResponse.desde(membresia);
	}

	@Transactional(readOnly = true)
	public List<MembresiaResponse> listar() {
		return membresiaRepository.findAll().stream()
				.map(MembresiaResponse::desde)
				.toList();
	}

	@Transactional(readOnly = true)
	public MembresiaResponse obtenerPorId(Long id) {
		return MembresiaResponse.desde(buscar(id));
	}

	@Transactional(readOnly = true)
	public List<HistorialPrecioResponse> historialPrecios(Long id) {
		buscar(id);
		return historialRepository.findByMembresiaIdOrderByFechaDescIdDesc(id).stream()
				.map(HistorialPrecioResponse::desde)
				.toList();
	}

	@Transactional
	public void desactivar(Long adminId, Long id) {
		Membresia membresia = buscar(id);
		membresia.desactivar();
		auditoriaService.registrar(adminId, "DESACTIVAR_PLAN", "PLAN", id,
				"Plan \"" + membresia.getNombre() + "\" desactivado");
	}

	@Transactional
	public void reactivar(Long adminId, Long id) {
		Membresia membresia = buscar(id);
		membresia.reactivar();
		auditoriaService.registrar(adminId, "REACTIVAR_PLAN", "PLAN", id,
				"Plan \"" + membresia.getNombre() + "\" reactivado");
	}

	Membresia buscar(Long id) {
		return membresiaRepository.findById(id)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "membresia no encontrada"));
	}

	private String emailDe(Long adminId) {
		return usuarioRepository.findById(adminId).map(u -> u.getEmail()).orElse(null);
	}
}
