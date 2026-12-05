package com.mediconecta.modulos.tickets.ia;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import com.mediconecta.seguridad.UserPrincipal;


@RestController
public class SugerenciaController {

	private final SugerenciaService service;

	public SugerenciaController(SugerenciaService service) {
		this.service = service;
	}

	@PostMapping("/api/tickets/{id}/sugerencia")
	@PreAuthorize("hasRole('ADMIN')")
	public SugerenciaResponse sugerir(@AuthenticationPrincipal UserPrincipal principal, @PathVariable Long id) {
		return service.sugerir(principal.getId(), id);
	}
}
