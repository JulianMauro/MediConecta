package com.mediconecta.modulos.membresia.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.mediconecta.modulos.membresia.dto.HistorialPrecioResponse;
import com.mediconecta.modulos.membresia.dto.MembresiaRequest;
import com.mediconecta.modulos.membresia.dto.MembresiaResponse;
import com.mediconecta.modulos.membresia.service.MembresiaService;
import com.mediconecta.seguridad.UserPrincipal;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/membresias")
public class MembresiaController {

	private final MembresiaService membresiaService;

	public MembresiaController(MembresiaService membresiaService) {
		this.membresiaService = membresiaService;
	}

	@PostMapping
	@PreAuthorize("hasRole('FINANZAS')")
	public ResponseEntity<MembresiaResponse> crear(@AuthenticationPrincipal UserPrincipal principal,
			@Valid @RequestBody MembresiaRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(membresiaService.crear(principal.getId(), request));
	}

	@PutMapping("/{id}")
	@PreAuthorize("hasRole('FINANZAS')")
	public ResponseEntity<MembresiaResponse> actualizar(@AuthenticationPrincipal UserPrincipal principal,
			@PathVariable Long id, @Valid @RequestBody MembresiaRequest request) {
		return ResponseEntity.ok(membresiaService.actualizar(principal.getId(), id, request));
	}

	@GetMapping
	public ResponseEntity<List<MembresiaResponse>> listar() {
		return ResponseEntity.ok(membresiaService.listar());
	}

	@GetMapping("/{id}")
	public ResponseEntity<MembresiaResponse> obtener(@PathVariable Long id) {
		return ResponseEntity.ok(membresiaService.obtenerPorId(id));
	}

	@GetMapping("/{id}/historial-precios")
	@PreAuthorize("hasRole('FINANZAS')")
	public ResponseEntity<List<HistorialPrecioResponse>> historialPrecios(@PathVariable Long id) {
		return ResponseEntity.ok(membresiaService.historialPrecios(id));
	}

	@DeleteMapping("/{id}")
	@PreAuthorize("hasRole('FINANZAS')")
	public ResponseEntity<Void> desactivar(@AuthenticationPrincipal UserPrincipal principal, @PathVariable Long id) {
		membresiaService.desactivar(principal.getId(), id);
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/{id}/reactivar")
	@PreAuthorize("hasRole('FINANZAS')")
	public ResponseEntity<Void> reactivar(@AuthenticationPrincipal UserPrincipal principal, @PathVariable Long id) {
		membresiaService.reactivar(principal.getId(), id);
		return ResponseEntity.noContent().build();
	}
}
