package com.mediconecta.modulos.cupon.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.mediconecta.modulos.cupon.dto.CuponDto.CuponRequest;
import com.mediconecta.modulos.cupon.dto.CuponDto.CuponResponse;
import com.mediconecta.modulos.cupon.dto.CuponDto.PrevisualizacionCupon;
import com.mediconecta.modulos.cupon.service.CuponService;
import com.mediconecta.seguridad.UserPrincipal;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api")
public class CuponController {

	private final CuponService cuponService;

	public CuponController(CuponService cuponService) {
		this.cuponService = cuponService;
	}

	/** Cualquier cliente logueado: cuanto le sale el plan con este codigo. */
	@GetMapping("/cupones/validar")
	public ResponseEntity<PrevisualizacionCupon> validar(@AuthenticationPrincipal UserPrincipal principal,
			@RequestParam String codigo, @RequestParam Long membresiaId) {
		return ResponseEntity.ok(cuponService.previsualizar(principal.getId(), codigo, membresiaId));
	}

	@GetMapping("/admin/cupones")
	@PreAuthorize("hasRole('FINANZAS')")
	public ResponseEntity<List<CuponResponse>> listar() {
		return ResponseEntity.ok(cuponService.listar());
	}

	@PostMapping("/admin/cupones")
	@PreAuthorize("hasRole('FINANZAS')")
	public ResponseEntity<CuponResponse> crear(@AuthenticationPrincipal UserPrincipal principal,
			@Valid @RequestBody CuponRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(cuponService.crear(principal.getId(), request));
	}

	@PutMapping("/admin/cupones/{id}")
	@PreAuthorize("hasRole('FINANZAS')")
	public ResponseEntity<CuponResponse> actualizar(@AuthenticationPrincipal UserPrincipal principal,
			@PathVariable Long id, @Valid @RequestBody CuponRequest request) {
		return ResponseEntity.ok(cuponService.actualizar(principal.getId(), id, request));
	}

	@PostMapping("/admin/cupones/{id}/activar")
	@PreAuthorize("hasRole('FINANZAS')")
	public ResponseEntity<Void> activar(@AuthenticationPrincipal UserPrincipal principal, @PathVariable Long id) {
		cuponService.cambiarEstado(principal.getId(), id, true);
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/admin/cupones/{id}/desactivar")
	@PreAuthorize("hasRole('FINANZAS')")
	public ResponseEntity<Void> desactivar(@AuthenticationPrincipal UserPrincipal principal, @PathVariable Long id) {
		cuponService.cambiarEstado(principal.getId(), id, false);
		return ResponseEntity.noContent().build();
	}
}
