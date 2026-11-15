package com.mediconecta.modulos.mantenimiento.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.mediconecta.modulos.mantenimiento.dto.AbrirOrdenRequest;
import com.mediconecta.modulos.mantenimiento.dto.CerrarOrdenRequest;
import com.mediconecta.modulos.mantenimiento.dto.OrdenReparacionResponse;
import com.mediconecta.modulos.mantenimiento.dto.ServicePendienteResponse;
import com.mediconecta.modulos.mantenimiento.entity.EstadoOrden;
import com.mediconecta.modulos.mantenimiento.service.MantenimientoService;
import com.mediconecta.seguridad.UserPrincipal;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/admin/mantenimiento")
@PreAuthorize("hasRole('OPERADOR')")
public class MantenimientoController {

	private final MantenimientoService mantenimientoService;

	public MantenimientoController(MantenimientoService mantenimientoService) {
		this.mantenimientoService = mantenimientoService;
	}

	@GetMapping("/ordenes")
	public ResponseEntity<List<OrdenReparacionResponse>> listar(@RequestParam(required = false) EstadoOrden estado) {
		return ResponseEntity.ok(mantenimientoService.listar(estado));
	}

	@PostMapping("/ordenes")
	public ResponseEntity<OrdenReparacionResponse> abrir(@AuthenticationPrincipal UserPrincipal principal,
			@Valid @RequestBody AbrirOrdenRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(mantenimientoService.abrir(principal.getId(), request));
	}

	@PostMapping("/ordenes/{id}/cerrar")
	public ResponseEntity<OrdenReparacionResponse> cerrar(@AuthenticationPrincipal UserPrincipal principal,
			@PathVariable Long id, @Valid @RequestBody CerrarOrdenRequest request) {
		return ResponseEntity.ok(mantenimientoService.cerrar(principal.getId(), id, request));
	}

	@GetMapping("/bicicletas/{id}/historial")
	public ResponseEntity<List<OrdenReparacionResponse>> historial(@PathVariable Long id) {
		return ResponseEntity.ok(mantenimientoService.historial(id));
	}

	@GetMapping("/service-vencidos")
	public ResponseEntity<List<ServicePendienteResponse>> serviceVencidos() {
		return ResponseEntity.ok(mantenimientoService.serviceVencidos());
	}
}
