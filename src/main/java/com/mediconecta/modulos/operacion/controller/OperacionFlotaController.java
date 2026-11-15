package com.mediconecta.modulos.operacion.controller;

import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.mediconecta.modulos.operacion.dto.OperacionDto.AlmacenDestinoRequest;
import com.mediconecta.modulos.operacion.dto.OperacionDto.AplicarRebalanceoRequest;
import com.mediconecta.modulos.operacion.dto.OperacionDto.Inconsistencia;
import com.mediconecta.modulos.operacion.dto.OperacionDto.InventarioAlmacen;
import com.mediconecta.modulos.operacion.dto.OperacionDto.RebalanceoResponse;
import com.mediconecta.modulos.operacion.service.OperacionFlotaService;
import com.mediconecta.seguridad.UserPrincipal;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/admin/flota")
@PreAuthorize("hasRole('OPERADOR')")
public class OperacionFlotaController {

	private final OperacionFlotaService operacionFlotaService;

	public OperacionFlotaController(OperacionFlotaService operacionFlotaService) {
		this.operacionFlotaService = operacionFlotaService;
	}

	@GetMapping("/rebalanceo")
	public ResponseEntity<RebalanceoResponse> rebalanceo() {
		return ResponseEntity.ok(operacionFlotaService.rebalanceo());
	}

	@PostMapping("/rebalanceo/aplicar")
	public ResponseEntity<Map<String, Long>> aplicar(@AuthenticationPrincipal UserPrincipal principal,
			@Valid @RequestBody AplicarRebalanceoRequest request) {
		Long movimientoId = operacionFlotaService.aplicarRebalanceo(principal.getId(), request);
		return ResponseEntity.ok(Map.of("movimientoId", movimientoId));
	}

	@GetMapping("/inventario")
	public ResponseEntity<List<InventarioAlmacen>> inventario() {
		return ResponseEntity.ok(operacionFlotaService.inventario());
	}

	@GetMapping("/inconsistencias")
	public ResponseEntity<List<Inconsistencia>> inconsistencias() {
		return ResponseEntity.ok(operacionFlotaService.inconsistencias());
	}

	@PostMapping("/inconsistencias/anclajes/{id}/liberar")
	public ResponseEntity<Void> liberarAnclaje(@AuthenticationPrincipal UserPrincipal principal,
			@PathVariable Long id) {
		operacionFlotaService.liberarAnclaje(principal.getId(), id);
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/inconsistencias/bicicletas/{id}/a-almacen")
	public ResponseEntity<Void> biciAAlmacen(@AuthenticationPrincipal UserPrincipal principal, @PathVariable Long id,
			@Valid @RequestBody AlmacenDestinoRequest request) {
		operacionFlotaService.biciAAlmacen(principal.getId(), id, request.almacenId());
		return ResponseEntity.noContent().build();
	}
}
