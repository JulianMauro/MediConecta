package com.mediconecta.modulos.admin.controller;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.mediconecta.modulos.admin.dto.AdminDto.ConfirmarPagoDirectoRequest;
import com.mediconecta.modulos.admin.service.AccionDirectaService;
import com.mediconecta.modulos.soporte.dto.CerrarViajeRequest;
import com.mediconecta.modulos.soporte.dto.MotivoRequest;
import com.mediconecta.seguridad.UserPrincipal;

import jakarta.validation.Valid;

/** Acciones directas del panel: sin ticket de por medio, con motivo obligatorio y registro de auditoria. */
@RestController
@RequestMapping("/api/admin/acciones")
@PreAuthorize("hasRole('ADMIN')")
public class AccionDirectaController {

	private final AccionDirectaService acciones;

	public AccionDirectaController(AccionDirectaService acciones) {
		this.acciones = acciones;
	}

	@PostMapping("/viajes/{id}/cerrar")
	public ResponseEntity<Map<String, String>> cerrarViaje(@AuthenticationPrincipal UserPrincipal principal,
			@PathVariable Long id, @Valid @RequestBody CerrarViajeRequest request) {
		return ok(acciones.cerrarViaje(principal.getId(), id, request));
	}

	@PostMapping("/strikes/{id}/anular")
	public ResponseEntity<Map<String, String>> anularStrike(@AuthenticationPrincipal UserPrincipal principal,
			@PathVariable Long id, @Valid @RequestBody MotivoRequest request) {
		return ok(acciones.anularStrike(principal.getId(), id, request.motivo()));
	}

	@PostMapping("/pagos/{id}/confirmar")
	public ResponseEntity<Map<String, String>> confirmarPago(@AuthenticationPrincipal UserPrincipal principal,
			@PathVariable Long id, @Valid @RequestBody ConfirmarPagoDirectoRequest request) {
		return ok(acciones.confirmarPago(principal.getId(), id, request.referencia(), request.motivo()));
	}

	@PostMapping("/usuarios/{id}/desbloquear")
	public ResponseEntity<Map<String, String>> desbloquear(@AuthenticationPrincipal UserPrincipal principal,
			@PathVariable Long id, @Valid @RequestBody MotivoRequest request) {
		return ok(acciones.desbloquear(principal.getId(), id, request.motivo()));
	}

	@PostMapping("/anclajes/{id}/fuera-de-servicio")
	public ResponseEntity<Map<String, String>> anclajeFueraDeServicio(@AuthenticationPrincipal UserPrincipal principal,
			@PathVariable Long id, @Valid @RequestBody MotivoRequest request) {
		return ok(acciones.anclajeFueraDeServicio(principal.getId(), id, request.motivo()));
	}

	@PostMapping("/anclajes/{id}/habilitar")
	public ResponseEntity<Map<String, String>> habilitarAnclaje(@AuthenticationPrincipal UserPrincipal principal,
			@PathVariable Long id, @Valid @RequestBody MotivoRequest request) {
		return ok(acciones.habilitarAnclaje(principal.getId(), id, request.motivo()));
	}

	private static ResponseEntity<Map<String, String>> ok(String resultado) {
		return ResponseEntity.ok(Map.of("resultado", resultado));
	}
}
