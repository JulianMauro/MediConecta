package com.mediconecta.mensajeria.muertos;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;


@RestController
@RequestMapping("/api/admin/mensajes-muertos")
@PreAuthorize("hasRole('ADMIN')")
public class ColaMuertosController {

	private final ColaMuertosService service;

	public ColaMuertosController(ColaMuertosService service) {
		this.service = service;
	}

	@GetMapping
	public List<MensajeMuerto> listar() {
		return service.listar();
	}

	@PostMapping("/reprocesar")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void reprocesar(@RequestParam String id) {
		service.reprocesar(id);
	}
}
