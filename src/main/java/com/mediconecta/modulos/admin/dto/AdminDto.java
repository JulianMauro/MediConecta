package com.mediconecta.modulos.admin.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.mediconecta.modulos.auditoria.dto.RegistroAuditoriaResponse;
import com.mediconecta.modulos.flota.entity.EstadoBicicleta;
import com.mediconecta.modulos.mantenimiento.dto.OrdenReparacionResponse;
import com.mediconecta.modulos.membresia.entity.EstadoSuscripcion;
import com.mediconecta.modulos.pago.dto.PagoAdminDto.PagoAdminResponse;
import com.mediconecta.modulos.usuario.entity.Rol;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Tablas globales, buscador, fichas 360 y estado del sistema del panel de admin. */
public final class AdminDto {

	private AdminDto() {
	}

	public record ConfirmarPagoDirectoRequest(
			@Size(max = 100, message = "la referencia no puede superar los 100 caracteres")
			String referencia,

			@NotBlank(message = "el motivo es obligatorio")
			@Size(max = 300, message = "el motivo no puede superar los 300 caracteres")
			String motivo
	) {
	}

	// ------------------------------------------------------------------ tablas globales

	public record ViajeAdminResponse(
			Long id,
			Long usuarioId,
			String usuarioEmail,
			Long bicicletaId,
			String bicicletaCodigo,
			String origen,
			String destino,
			String plan,
			Instant fechaInicio,
			Instant fechaFin,
			long duracionMinutos,
			boolean enCurso,
			boolean excedioTiempo,
			boolean excesoCondonado
	) {
	}

	public record SuscripcionAdminResponse(
			Long id,
			Long usuarioId,
			String usuarioEmail,
			String plan,
			Instant fechaInicio,
			Instant fechaFin,
			EstadoSuscripcion estado,
			/** ACTIVA y dentro de sus fechas. */
			boolean vigente
	) {
	}

	// ------------------------------------------------------------------ buscador

	public record ResultadoBusqueda(
			/** USUARIO, BICICLETA, ESTACION, ALMACEN, PAGO, VIAJE, CUPON, PLAN. */
			String tipo,
			Long id,
			String titulo,
			String detalle,
			/** Ruta del front donde se ve. */
			String ruta
	) {
	}

	public record BusquedaResponse(String q, List<ResultadoBusqueda> resultados) {
	}

	// ------------------------------------------------------------------ ficha 360

	public record UsuarioFicha(
			Long id,
			String nombre,
			String apellido,
			String email,
			String dni,
			String telefono,
			Rol rol,
			boolean activo,
			boolean esPrueba,
			Instant fechaCreacion
	) {
	}

	public record BloqueoFicha(Instant desde, String motivo) {
	}

	public record StrikeFicha(Long id, Long viajeId, String estado, Instant fecha, BigDecimal monto, Long pagoId) {
	}

	public record TicketFicha(Long id, String categoria, String estado, Instant fecha, String motivo) {
	}

	public record TotalesUsuario(long viajes, BigDecimal totalPagado, long strikesActivos, long ticketsAbiertos) {
	}

	public record FichaUsuarioResponse(
			UsuarioFicha usuario,
			SuscripcionAdminResponse planVigente,
			BloqueoFicha bloqueo,
			TotalesUsuario totales,
			List<SuscripcionAdminResponse> suscripciones,
			List<StrikeFicha> strikes,
			List<ViajeAdminResponse> viajes,
			List<PagoAdminResponse> pagos,
			List<TicketFicha> tickets,
			List<RegistroAuditoriaResponse> auditoria
	) {
	}

	public record FichaBicicletaResponse(
			Long id,
			String codigo,
			EstadoBicicleta estado,
			/** "Dock 4 de Congreso" o "Almacén Depósito Clase". */
			String ubicacion,
			Instant ubicacionDesde,
			long viajesTotales,
			List<ViajeAdminResponse> viajes,
			List<OrdenReparacionResponse> ordenes,
			List<RegistroAuditoriaResponse> auditoria
	) {
	}

	// ------------------------------------------------------------------ sistema

	public record SistemaResponse(
			Instant ahora,
			String zona,
			long uptimeSegundos,
			String java,
			Map<String, Object> baseDeDatos,
			Map<String, Object> colaMensajes,
			Map<String, Object> pasarelaPagos,
			Map<String, Object> vencimientos,
			Map<String, Object> memoria,
			Map<String, Long> contadores
	) {
	}
}
