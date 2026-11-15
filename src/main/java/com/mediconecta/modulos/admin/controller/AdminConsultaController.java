package com.mediconecta.modulos.admin.controller;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.mediconecta.modulos.admin.dto.AdminDto.BusquedaResponse;
import com.mediconecta.modulos.admin.dto.AdminDto.FichaBicicletaResponse;
import com.mediconecta.modulos.admin.dto.AdminDto.FichaUsuarioResponse;
import com.mediconecta.modulos.admin.dto.AdminDto.SistemaResponse;
import com.mediconecta.modulos.admin.dto.AdminDto.SuscripcionAdminResponse;
import com.mediconecta.modulos.admin.dto.AdminDto.ViajeAdminResponse;
import com.mediconecta.modulos.admin.service.BusquedaFichaService;
import com.mediconecta.modulos.admin.service.DatosAdminService;
import com.mediconecta.modulos.admin.service.SistemaService;
import com.mediconecta.modulos.membresia.entity.EstadoSuscripcion;

/**
 * Consultas del panel: tablas globales, buscador, fichas 360 y estado del sistema. Todas son de
 * solo lectura, asi que las puede ver un AUDITOR ademas de un ADMIN.
 */
@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('AUDITOR')")
public class AdminConsultaController {

	private static final ZoneId ZONA = ZoneId.of("America/Argentina/Buenos_Aires");

	private final DatosAdminService datosService;
	private final BusquedaFichaService busquedaService;
	private final SistemaService sistemaService;

	public AdminConsultaController(DatosAdminService datosService, BusquedaFichaService busquedaService,
			SistemaService sistemaService) {
		this.datosService = datosService;
		this.busquedaService = busquedaService;
		this.sistemaService = sistemaService;
	}

	@GetMapping("/datos/viajes")
	public ResponseEntity<Page<ViajeAdminResponse>> viajes(
			@RequestParam(required = false) Boolean enCurso,
			@RequestParam(required = false) Boolean excedio,
			@RequestParam(required = false) String q,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
			@RequestParam(defaultValue = "0") int pagina,
			@RequestParam(defaultValue = "25") int tamano) {
		return ResponseEntity.ok(datosService.viajes(enCurso, excedio, q, inicio(desde), fin(hasta), pagina, tamano));
	}

	@GetMapping("/datos/suscripciones")
	public ResponseEntity<Page<SuscripcionAdminResponse>> suscripciones(
			@RequestParam(required = false) EstadoSuscripcion estado,
			@RequestParam(required = false) String q,
			@RequestParam(defaultValue = "0") int pagina,
			@RequestParam(defaultValue = "25") int tamano) {
		return ResponseEntity.ok(datosService.suscripciones(estado, q, pagina, tamano));
	}

	@GetMapping("/buscar")
	public ResponseEntity<BusquedaResponse> buscar(@RequestParam String q) {
		return ResponseEntity.ok(busquedaService.buscar(q));
	}

	@GetMapping("/fichas/usuarios/{id}")
	public ResponseEntity<FichaUsuarioResponse> fichaUsuario(@PathVariable Long id) {
		return ResponseEntity.ok(busquedaService.fichaUsuario(id));
	}

	@GetMapping("/fichas/bicicletas/{id}")
	public ResponseEntity<FichaBicicletaResponse> fichaBicicleta(@PathVariable Long id) {
		return ResponseEntity.ok(busquedaService.fichaBicicleta(id));
	}

	@GetMapping("/sistema")
	public ResponseEntity<SistemaResponse> sistema() {
		return ResponseEntity.ok(sistemaService.estado());
	}

	private static Instant inicio(LocalDate dia) {
		return dia == null ? null : dia.atStartOfDay(ZONA).toInstant();
	}

	private static Instant fin(LocalDate dia) {
		return dia == null ? null : dia.plusDays(1).atStartOfDay(ZONA).toInstant();
	}
}
