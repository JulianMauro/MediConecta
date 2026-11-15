package com.mediconecta.modulos.operacion.dto;

import java.time.Instant;
import java.util.List;

import com.mediconecta.modulos.flota.entity.EstadoBicicleta;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

/** Respuestas y pedidos de los tableros operativos de flota: rebalanceo, inventario e inconsistencias. */
public final class OperacionDto {

	private OperacionDto() {
	}

	/** Foto de una estacion: cuanto de su capacidad esta llena. */
	public record EstadoEstacion(
			Long estacionId,
			String nombre,
			int docksOperativos,
			int docksLibres,
			int bicisDisponibles,
			/** 0..1: bicis disponibles sobre docks operativos. */
			double ocupacion,
			/** LLENA, EQUILIBRADA o VACIA. */
			String situacion
	) {
	}

	public record SugerenciaRebalanceo(
			Long origenEstacionId,
			String origenNombre,
			Long destinoEstacionId,
			String destinoNombre,
			int cantidad,
			List<Long> bicicletaIds,
			List<String> bicicletaCodigos,
			String motivo
	) {
	}

	public record RebalanceoResponse(
			List<EstadoEstacion> estaciones,
			List<SugerenciaRebalanceo> sugerencias
	) {
	}

	public record AplicarRebalanceoRequest(
			@NotNull(message = "la estacion de origen es obligatoria")
			Long origenEstacionId,
			@NotNull(message = "la estacion de destino es obligatoria")
			Long destinoEstacionId,
			@NotEmpty(message = "elegí al menos una bicicleta")
			List<Long> bicicletaIds
	) {
	}

	public record BiciEnAlmacen(
			Long id,
			String codigo,
			EstadoBicicleta estado,
			/** Null en las bicis anteriores a que se registrara la fecha de ingreso. */
			Instant desde,
			Long dias
	) {
	}

	public record InventarioAlmacen(
			Long almacenId,
			String nombre,
			int capacidad,
			int ocupadas,
			List<BiciEnAlmacen> bicicletas
	) {
	}

	public record Inconsistencia(
			/** BICI_EN_VIAJE_SIN_VIAJE, VIAJE_ABIERTO_HACE_HORAS, DOCK_OCUPADO_SIN_BICI, BICI_ANCLADA_EN_DOCK_LIBRE, BICI_DISPONIBLE_SIN_ANCLAJE. */
			String tipo,
			/** ALTA o MEDIA. */
			String severidad,
			/** BICICLETA, VIAJE o ANCLAJE. */
			String entidad,
			Long entidadId,
			String descripcion,
			/** Que se puede hacer desde el panel: LIBERAR_ANCLAJE, BICI_A_ALMACEN, CERRAR_VIAJE o null. */
			String accion
	) {
	}

	public record AlmacenDestinoRequest(
			@NotNull(message = "elegí el almacen")
			Long almacenId
	) {
	}
}
