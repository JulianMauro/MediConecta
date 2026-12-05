package com.mediconecta.modulos.viaje.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mediconecta.modulos.viaje.dto.EstadisticaViajesResponse;
import com.mediconecta.modulos.viaje.entity.EstadisticaViajes;
import com.mediconecta.modulos.viaje.repository.EstadisticaViajesRepository;


@Service
public class EstadisticaViajesService {

	private final EstadisticaViajesRepository repository;

	public EstadisticaViajesService(EstadisticaViajesRepository repository) {
		this.repository = repository;
	}

	@Transactional
	public void sumar(Long usuarioId, long minutos) {
		EstadisticaViajes estadistica = repository.findById(usuarioId)
				.orElseGet(() -> repository.save(new EstadisticaViajes(usuarioId)));
		estadistica.sumar(minutos);
	}

	@Transactional(readOnly = true)
	public EstadisticaViajesResponse obtener(Long usuarioId) {
		return repository.findById(usuarioId)
				.map(e -> new EstadisticaViajesResponse(e.getViajes(), e.getMinutos()))
				.orElse(new EstadisticaViajesResponse(0, 0));
	}
}
