package com.mediconecta.modulos.almacen.service;

import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.mediconecta.modulos.auditoria.service.AuditoriaService;
import com.mediconecta.modulos.flota.repository.BicicletaRepository;
import com.mediconecta.modulos.almacen.dto.AlmacenRequest;
import com.mediconecta.modulos.almacen.dto.AlmacenResponse;
import com.mediconecta.modulos.almacen.entity.Almacen;
import com.mediconecta.modulos.almacen.repository.AlmacenRepository;


@Service
public class AlmacenService {

	private final AlmacenRepository almacenRepository;
	private final BicicletaRepository bicicletaRepository;
	private final AuditoriaService auditoriaService;

	public AlmacenService(AlmacenRepository almacenRepository, BicicletaRepository bicicletaRepository,
			AuditoriaService auditoriaService) {
		this.almacenRepository = almacenRepository;
		this.bicicletaRepository = bicicletaRepository;
		this.auditoriaService = auditoriaService;
	}

	@Transactional
	public AlmacenResponse crear(Long adminId, AlmacenRequest request) {
		Almacen almacen = almacenRepository
				.save(new Almacen(request.nombre(), request.direccion(), request.capacidad()));
		auditoriaService.registrar(adminId, "CREAR_ALMACEN", "ALMACEN", almacen.getId(),
				"Almacen \"" + almacen.getNombre() + "\" con " + almacen.getCapacidad() + " lugares");
		return AlmacenResponse.desde(almacen);
	}

	/** La capacidad no puede quedar por debajo de las bicis que ya hay adentro. */
	@Transactional
	public AlmacenResponse actualizar(Long adminId, Long id, AlmacenRequest request) {
		Almacen almacen = buscar(id);
		long adentro = bicicletaRepository.countByAlmacenId(id);
		if (request.capacidad() < adentro) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"el almacen tiene " + adentro + " bicis: la capacidad no puede ser menor");
		}
		almacen.actualizar(request.nombre(), request.direccion(), request.capacidad());
		auditoriaService.registrar(adminId, "EDITAR_ALMACEN", "ALMACEN", id,
				"Almacen \"" + almacen.getNombre() + "\" editado");
		return AlmacenResponse.desde(almacen);
	}

	/** Solo se borra un almacen vacio y sin historial de movimientos. */
	@Transactional
	public void eliminar(Long adminId, Long id) {
		Almacen almacen = buscar(id);
		if (bicicletaRepository.countByAlmacenId(id) > 0) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "el almacen tiene bicis: movelas antes de borrarlo");
		}
		try {
			almacenRepository.delete(almacen);
			almacenRepository.flush();
		} catch (DataIntegrityViolationException e) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"el almacen tiene historial de movimientos: no se puede borrar");
		}
		auditoriaService.registrar(adminId, "ELIMINAR_ALMACEN", "ALMACEN", id,
				"Almacen \"" + almacen.getNombre() + "\" eliminado");
	}

	@Transactional(readOnly = true)
	public List<AlmacenResponse> listar() {
		return almacenRepository.findAll().stream()
				.map(AlmacenResponse::desde)
				.toList();
	}

	@Transactional(readOnly = true)
	public AlmacenResponse obtenerPorId(Long id) {
		return AlmacenResponse.desde(buscar(id));
	}

	Almacen buscar(Long id) {
		return almacenRepository.findById(id)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "almacen no encontrado"));
	}
}
