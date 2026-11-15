package com.mediconecta.modulos.auditoria.controller;

import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.mediconecta.modulos.auditoria.dto.RegistroAuditoriaResponse;
import com.mediconecta.modulos.auditoria.service.AuditoriaService;

@RestController
@RequestMapping("/api/admin/auditoria")
@PreAuthorize("hasRole('AUDITOR')")
public class AuditoriaController {

	private final AuditoriaService auditoriaService;

	public AuditoriaController(AuditoriaService auditoriaService) {
		this.auditoriaService = auditoriaService;
	}

	@GetMapping
	public ResponseEntity<Page<RegistroAuditoriaResponse>> buscar(
			@RequestParam(required = false) String entidad,
			@RequestParam(required = false) String accion,
			@RequestParam(required = false) Long entidadId,
			@RequestParam(required = false) String q,
			@RequestParam(defaultValue = "0") int pagina,
			@RequestParam(defaultValue = "50") int tamano) {
		return ResponseEntity.ok(auditoriaService.buscar(entidad, accion, entidadId, q, pagina, tamano));
	}
}
