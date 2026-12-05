package com.mediconecta.modulos.estacion.habilitacion;

import org.springframework.stereotype.Service;

import com.mediconecta.modulos.estacion.dto.EstacionResponse;
import com.mediconecta.modulos.estacion.service.EstacionService;


/**
 * Verifica una estacion contra el registro municipal. Sin @Transactional a proposito: la llamada
 * externa queda afuera de la transaccion, para no retener una conexion a la base mientras espera.
 */
@Service
public class HabilitacionService {

	private final EstacionService estacionService;
	private final RegistroMunicipalCliente registro;

	public HabilitacionService(EstacionService estacionService, RegistroMunicipalCliente registro) {
		this.estacionService = estacionService;
		this.registro = registro;
	}

	public EstacionResponse verificar(Long estacionId) {
		String direccion = estacionService.obtenerPorId(estacionId).direccion();
		return estacionService.registrarHabilitacion(estacionId, registro.consultar(direccion));
	}
}
