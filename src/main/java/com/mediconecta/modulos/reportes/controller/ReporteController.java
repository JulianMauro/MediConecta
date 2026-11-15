package com.mediconecta.modulos.reportes.controller;

import java.nio.charset.StandardCharsets;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.mediconecta.modulos.reportes.csv.ExportadorCsv;
import com.mediconecta.modulos.reportes.dto.OperacionResponse;
import com.mediconecta.modulos.reportes.dto.ReporteResponse;
import com.mediconecta.modulos.reportes.dto.ReporteTabular;
import com.mediconecta.modulos.reportes.dto.ResumenResponse;
import com.mediconecta.modulos.reportes.service.RangoFechas;
import com.mediconecta.modulos.reportes.service.ReporteComercialService;
import com.mediconecta.modulos.reportes.service.ReporteFlotaService;
import com.mediconecta.modulos.reportes.service.ReporteOperacionService;
import com.mediconecta.modulos.reportes.service.ReporteSoporteService;
import com.mediconecta.modulos.reportes.service.ReporteUsuariosService;
import com.mediconecta.modulos.reportes.service.ReportesConfig;
import com.mediconecta.modulos.reportes.service.ResumenService;
import com.mediconecta.seguridad.UserPrincipal;

/**
 * Informacion del panel de admin. Solo lectura; ADMIN incluye a SUPERADMIN.
 *
 * <p>{@code desde} y {@code hasta} son fechas locales (AAAA-MM-DD) y {@code hasta} es inclusivo.
 * {@code incluirPrueba} deja entrar las cuentas marcadas como de prueba (por defecto quedan afuera).
 */
@RestController
@RequestMapping("/api/reportes")
@PreAuthorize("hasRole('AUDITOR')")
public class ReporteController {

	private static final Logger log = LoggerFactory.getLogger(ReporteController.class);

	private final ResumenService resumenService;
	private final ReporteOperacionService operacionService;
	private final ReporteComercialService comercialService;
	private final ReporteSoporteService soporteService;
	private final ReporteFlotaService flotaService;
	private final ReporteUsuariosService usuariosService;
	private final ReportesConfig config;

	public ReporteController(ResumenService resumenService, ReporteOperacionService operacionService,
			ReporteComercialService comercialService, ReporteSoporteService soporteService,
			ReporteFlotaService flotaService, ReporteUsuariosService usuariosService, ReportesConfig config) {
		this.resumenService = resumenService;
		this.operacionService = operacionService;
		this.comercialService = comercialService;
		this.soporteService = soporteService;
		this.flotaService = flotaService;
		this.usuariosService = usuariosService;
		this.config = config;
	}

	@GetMapping("/resumen")
	public ResponseEntity<ResumenResponse> resumen() {
		return ResponseEntity.ok(resumenService.resumen());
	}

	@GetMapping("/operacion")
	public ResponseEntity<OperacionResponse> operacion(@RequestParam(required = false) String desde,
			@RequestParam(required = false) String hasta, @RequestParam(required = false) String agrupar,
			@RequestParam(defaultValue = "false") boolean comparar,
			@RequestParam(defaultValue = "false") boolean incluirPrueba) {
		return ResponseEntity.ok(operacionService.operacion(rango(desde, hasta, agrupar), comparar, incluirPrueba));
	}

	@GetMapping("/comercial")
	public ResponseEntity<ReporteResponse> comercial(@RequestParam(required = false) String desde,
			@RequestParam(required = false) String hasta, @RequestParam(required = false) String agrupar,
			@RequestParam(defaultValue = "false") boolean comparar,
			@RequestParam(defaultValue = "false") boolean incluirPrueba) {
		return ResponseEntity.ok(comercialService.comercial(rango(desde, hasta, agrupar), comparar, incluirPrueba));
	}

	@GetMapping("/soporte")
	public ResponseEntity<ReporteResponse> soporte(@RequestParam(required = false) String desde,
			@RequestParam(required = false) String hasta, @RequestParam(required = false) String agrupar,
			@RequestParam(defaultValue = "false") boolean comparar,
			@RequestParam(defaultValue = "false") boolean incluirPrueba) {
		return ResponseEntity.ok(soporteService.soporte(rango(desde, hasta, agrupar), comparar, incluirPrueba));
	}

	@GetMapping("/flota")
	public ResponseEntity<ReporteResponse> flota(@RequestParam(required = false) String desde,
			@RequestParam(required = false) String hasta, @RequestParam(required = false) String agrupar,
			@RequestParam(defaultValue = "false") boolean comparar,
			@RequestParam(defaultValue = "false") boolean incluirPrueba) {
		return ResponseEntity.ok(flotaService.flota(rango(desde, hasta, agrupar), comparar, incluirPrueba));
	}

	@GetMapping("/usuarios")
	public ResponseEntity<ReporteResponse> usuarios(@RequestParam(required = false) String desde,
			@RequestParam(required = false) String hasta, @RequestParam(required = false) String agrupar,
			@RequestParam(defaultValue = "false") boolean comparar,
			@RequestParam(defaultValue = "false") boolean incluirPrueba) {
		return ResponseEntity.ok(usuariosService.usuarios(rango(desde, hasta, agrupar), comparar, incluirPrueba));
	}

	/**
	 * CSV de una tabla de un reporte (ver ExportadorCsv). Cada exportacion queda en el log: un CSV
	 * saca datos del sistema, y con tablas que llevan nombre y email eso es lo minimo que pide la
	 * Ley 25.326.
	 */
	@GetMapping("/{area}/csv")
	public ResponseEntity<byte[]> csv(@AuthenticationPrincipal UserPrincipal principal, @PathVariable String area,
			@RequestParam String tabla, @RequestParam(required = false) String desde,
			@RequestParam(required = false) String hasta, @RequestParam(required = false) String agrupar,
			@RequestParam(defaultValue = "false") boolean comparar,
			@RequestParam(defaultValue = "false") boolean incluirPrueba) {
		RangoFechas rango = rango(desde, hasta, agrupar);
		ReporteTabular reporte = switch (area) {
			case "operacion" -> operacionService.operacion(rango, comparar, incluirPrueba);
			case "comercial" -> comercialService.comercial(rango, comparar, incluirPrueba);
			case "soporte" -> soporteService.soporte(rango, comparar, incluirPrueba);
			case "flota" -> flotaService.flota(rango, comparar, incluirPrueba);
			case "usuarios" -> usuariosService.usuarios(rango, comparar, incluirPrueba);
			default -> throw new ResponseStatusException(HttpStatus.NOT_FOUND, "no existe el reporte '" + area + "'");
		};
		byte[] cuerpo = ExportadorCsv.tabla(reporte, tabla);
		log.info("exportacion CSV: usuarioId={} area={} tabla={} rango={}..{} incluirPrueba={}", principal.getId(), area,
				tabla, rango.desde(), rango.hasta(), incluirPrueba);

		String archivo = "reporte-%s-%s-%s_%s.csv".formatted(area, tabla.replaceAll("[^A-Za-z0-9._-]", "_"),
				rango.desde(), rango.hasta());
		return ResponseEntity.ok()
				.header(HttpHeaders.CONTENT_DISPOSITION,
						ContentDisposition.attachment().filename(archivo, StandardCharsets.UTF_8).build().toString())
				.contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
				.body(cuerpo);
	}

	private RangoFechas rango(String desde, String hasta, String agrupar) {
		return RangoFechas.de(desde, hasta, agrupar, config.zona(), config.maxDias());
	}
}
