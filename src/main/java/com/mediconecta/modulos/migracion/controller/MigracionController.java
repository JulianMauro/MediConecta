package com.mediconecta.modulos.migracion.controller;

import java.util.List;

import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.mediconecta.modulos.migracion.dto.MigracionResponse;
import com.mediconecta.modulos.migracion.dto.ReporteMigracion;
import com.mediconecta.modulos.migracion.dto.ResultadoMigracion;
import com.mediconecta.modulos.migracion.service.MigracionInvalidaException;
import com.mediconecta.modulos.migracion.service.MigracionService;
import com.mediconecta.seguridad.UserPrincipal;


/**
 * Migration Manager: una empresa que ya opera bicis migra su flota, sus planes y sus
 * usuarios subiendo un archivo.
 *
 * Solo SUPERADMIN, a nivel clase: crea usuarios (incluso ADMIN) y flota de a miles,
 * asi que ni un ADMIN entra. La jerarquia no aplica hacia arriba.
 */
@RestController
@RequestMapping("/api/migraciones")
@PreAuthorize("hasRole('SUPERADMIN')")
public class MigracionController {

	private static final Resource PLANTILLA = new ClassPathResource("migracion/plantilla-v1.json");

	private final MigracionService migracionService;

	public MigracionController(MigracionService migracionService) {
		this.migracionService = migracionService;
	}

	/** Dry-run: revisa el archivo y devuelve el reporte. No escribe nada en la base. */
	@PostMapping(path = "/validar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public ReporteMigracion validar(@RequestPart("archivo") MultipartFile archivo) {
		return migracionService.validar(archivo);
	}

	/**
	 * Ejecuta la migracion: revisa igual que /validar y, si no hay errores, crea todo en
	 * una transaccion. 201 con lo creado; 422 con el reporte si el archivo tiene errores;
	 * 409 si ya se migro o hay otra migracion en curso.
	 */
	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	public ResultadoMigracion ejecutar(@AuthenticationPrincipal UserPrincipal superadmin,
			@RequestPart("archivo") MultipartFile archivo) {
		return migracionService.ejecutar(superadmin, archivo);
	}

	@GetMapping
	public List<MigracionResponse> historial() {
		return migracionService.historial();
	}

	/** El body es el mismo reporte que devuelve /validar: la pantalla lo muestra igual. */
	@ExceptionHandler(MigracionInvalidaException.class)
	public ResponseEntity<ReporteMigracion> archivoConErrores(MigracionInvalidaException e) {
		return ResponseEntity.unprocessableContent().body(e.getReporte());
	}

	/** Archivo de ejemplo con las cuatro secciones, para que la empresa arme el suyo. */
	@GetMapping("/plantilla")
	public ResponseEntity<Resource> plantilla() {
		return ResponseEntity.ok()
				.contentType(MediaType.APPLICATION_JSON)
				.header(HttpHeaders.CONTENT_DISPOSITION,
						ContentDisposition.attachment().filename("plantilla-migracion-v1.json").build().toString())
				.body(PLANTILLA);
	}
}
