package com.mediconecta.modulos.estacion.controller;

import java.util.List;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.mediconecta.modulos.estacion.dto.AnclajeRequest;
import com.mediconecta.modulos.estacion.dto.AnclajeResponse;
import com.mediconecta.modulos.estacion.dto.EstacionRequest;
import com.mediconecta.modulos.estacion.dto.EstacionUpdateRequest;
import com.mediconecta.modulos.estacion.dto.EstacionResponse;
import com.mediconecta.modulos.estacion.habilitacion.HabilitacionService;
import com.mediconecta.modulos.estacion.service.AnclajeService;
import com.mediconecta.modulos.estacion.service.EstacionService;

import jakarta.validation.Valid;


@RestController
@RequestMapping("/api/estaciones")
public class EstacionController {

	private final EstacionService estacionService;
	private final AnclajeService anclajeService;
	private final HabilitacionService habilitacionService;

	public EstacionController(EstacionService estacionService, AnclajeService anclajeService,
			HabilitacionService habilitacionService) {
		this.estacionService = estacionService;
		this.anclajeService = anclajeService;
		this.habilitacionService = habilitacionService;
	}

	@PostMapping
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<EstacionResponse> crear(@Valid @RequestBody EstacionRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(estacionService.crear(request));
	}

	@GetMapping
	public ResponseEntity<List<EstacionResponse>> listar() {
		return ResponseEntity.ok(estacionService.listar());
	}

	@GetMapping("/{id}")
	public ResponseEntity<EstacionResponse> obtener(@PathVariable Long id) {
		return conETag(estacionService.obtenerPorId(id));
	}

	/** Con If-Match, solo guarda si nadie la modifico desde que se leyo (412 si no). */
	@PutMapping("/{id}")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<EstacionResponse> actualizar(@PathVariable Long id,
			@RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch,
			@Valid @RequestBody EstacionUpdateRequest request) {
		return conETag(estacionService.actualizar(id, request, version(ifMatch)));
	}

	private static ResponseEntity<EstacionResponse> conETag(EstacionResponse estacion) {
		return ResponseEntity.ok().eTag("\"" + estacion.version() + "\"").body(estacion);
	}

	private static Long version(String ifMatch) {
		if (ifMatch == null || ifMatch.equals("*")) {
			return null;
		}
		try {
			return Long.valueOf(ifMatch.replace("W/", "").replace("\"", "").trim());
		} catch (NumberFormatException e) {
			// Un ETag que no es nuestro no puede coincidir con ninguna version.
			return -1L;
		}
	}

	/** Consulta al registro municipal (SOAP) si el lugar esta habilitado y guarda el expediente. */
	@PostMapping("/{id}/habilitacion")
	@PreAuthorize("hasRole('ADMIN')")
	public EstacionResponse verificarHabilitacion(@PathVariable Long id) {
		return habilitacionService.verificar(id);
	}

	/** Completa las coordenadas de una estacion existente a partir de su direccion. */
	@PostMapping("/{id}/geocodificar")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<EstacionResponse> geocodificar(@PathVariable Long id) {
		return ResponseEntity.ok(estacionService.geocodificar(id));
	}

	@DeleteMapping("/{id}")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<Void> desactivar(@PathVariable Long id) {
		estacionService.desactivar(id);
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/{id}/anclajes")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<AnclajeResponse> agregarAnclaje(@PathVariable Long id,
			@Valid @RequestBody AnclajeRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(anclajeService.agregar(id, request));
	}

	@GetMapping("/{id}/anclajes")
	public ResponseEntity<List<AnclajeResponse>> listarAnclajes(@PathVariable Long id) {
		return ResponseEntity.ok(anclajeService.listarPorEstacion(id));
	}
}
