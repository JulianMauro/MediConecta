package com.mediconecta.modulos.membresia.controller;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.mediconecta.modulos.auditoria.service.AuditoriaService;
import com.mediconecta.modulos.membresia.service.VencimientoSuscripcionService;
import com.mediconecta.modulos.membresia.service.VencimientoSuscripcionService.Resultado;
import com.mediconecta.seguridad.UserPrincipal;

@RestController
@RequestMapping("/api/admin/suscripciones/vencimientos")
@PreAuthorize("hasRole('ADMIN')")
public class VencimientoController {

	private final VencimientoSuscripcionService vencimientoService;
	private final AuditoriaService auditoriaService;

	public VencimientoController(VencimientoSuscripcionService vencimientoService, AuditoriaService auditoriaService) {
		this.vencimientoService = vencimientoService;
		this.auditoriaService = auditoriaService;
	}

	/** Cuando corrio por ultima vez el job y que hizo. Vacio si todavia no corrio desde que arranco la app. */
	@GetMapping
	public ResponseEntity<Map<String, Object>> ultima() {
		Resultado r = vencimientoService.ultimaEjecucion();
		return ResponseEntity.ok(r == null ? Map.of("ejecutada", false)
				: Map.of("ejecutada", true, "ejecutadaEn", r.ejecutadaEn().toString(), "vencidas", r.vencidas(),
						"avisosPrevios", r.avisosPrevios()));
	}

	/** Corre la pasada ahora, sin esperar a la proxima hora. */
	@PostMapping("/ejecutar")
	public ResponseEntity<Resultado> ejecutar(@AuthenticationPrincipal UserPrincipal principal) {
		Resultado r = vencimientoService.procesar();
		auditoriaService.registrar(principal.getId(), "EJECUTAR_VENCIMIENTOS", "SUSCRIPCION", null,
				"Pasada manual: " + r.vencidas() + " vencidas, " + r.avisosPrevios() + " avisos previos");
		return ResponseEntity.ok(r);
	}
}
