package com.mediconecta.modulos.pago.controller;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.mediconecta.modulos.pago.dto.PagoAdminDto.ConciliacionResponse;
import com.mediconecta.modulos.pago.dto.PagoAdminDto.PagoAdminResponse;
import com.mediconecta.modulos.pago.dto.PagoAdminDto.ReembolsoRequest;
import com.mediconecta.modulos.pago.dto.PagoAdminDto.ReintentoMasivoResponse;
import com.mediconecta.modulos.pago.dto.PagoAdminDto.ReintentoResponse;
import com.mediconecta.modulos.pago.dto.PagoAdminDto.WebhookResponse;
import com.mediconecta.modulos.pago.entity.ConceptoPago;
import com.mediconecta.modulos.pago.entity.EstadoPago;
import com.mediconecta.modulos.pago.entity.ResultadoWebhook;
import com.mediconecta.modulos.pago.service.ConciliacionService;
import com.mediconecta.modulos.pago.service.PagoAdminService;
import com.mediconecta.modulos.pago.service.WebhookLogService;
import com.mediconecta.seguridad.UserPrincipal;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/admin/pagos")
@PreAuthorize("hasRole('FINANZAS')")
public class PagoAdminController {

	private static final ZoneId ZONA = ZoneId.of("America/Argentina/Buenos_Aires");

	private final PagoAdminService pagoAdminService;
	private final ConciliacionService conciliacionService;
	private final WebhookLogService webhookLogService;

	public PagoAdminController(PagoAdminService pagoAdminService, ConciliacionService conciliacionService,
			WebhookLogService webhookLogService) {
		this.pagoAdminService = pagoAdminService;
		this.conciliacionService = conciliacionService;
		this.webhookLogService = webhookLogService;
	}

	/** Tabla global de pagos con filtros. Las fechas son dias (hasta incluido). */
	@GetMapping
	public ResponseEntity<Page<PagoAdminResponse>> listar(
			@RequestParam(required = false) EstadoPago estado,
			@RequestParam(required = false) ConceptoPago concepto,
			@RequestParam(required = false) String q,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
			@RequestParam(defaultValue = "0") int pagina,
			@RequestParam(defaultValue = "50") int tamano) {
		return ResponseEntity.ok(pagoAdminService.listar(estado, concepto, q, inicio(desde), fin(hasta), pagina, tamano));
	}

	@PostMapping("/{id}/reembolsar")
	public ResponseEntity<PagoAdminResponse> reembolsar(@AuthenticationPrincipal UserPrincipal principal,
			@PathVariable Long id, @Valid @RequestBody ReembolsoRequest request) {
		return ResponseEntity.ok(pagoAdminService.reembolsar(principal.getId(), id, request.motivo()));
	}

	@PostMapping("/{id}/reintentar")
	public ResponseEntity<ReintentoResponse> reintentar(@AuthenticationPrincipal UserPrincipal principal,
			@PathVariable Long id) {
		return ResponseEntity.ok(pagoAdminService.reintentar(principal.getId(), id));
	}

	@PostMapping("/reintentar-pendientes")
	public ResponseEntity<ReintentoMasivoResponse> reintentarPendientes(
			@AuthenticationPrincipal UserPrincipal principal) {
		return ResponseEntity.ok(pagoAdminService.reintentarPendientes(principal.getId()));
	}

	/** Por defecto, los ultimos 30 dias. */
	@GetMapping("/conciliacion")
	public ResponseEntity<ConciliacionResponse> conciliacion(
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
		LocalDate hoy = LocalDate.now(ZONA);
		return ResponseEntity.ok(conciliacionService.conciliar(inicio(desde != null ? desde : hoy.minusDays(30)),
				fin(hasta != null ? hasta : hoy)));
	}

	@GetMapping("/webhooks")
	public ResponseEntity<Page<WebhookResponse>> webhooks(@RequestParam(required = false) ResultadoWebhook resultado,
			@RequestParam(defaultValue = "0") int pagina, @RequestParam(defaultValue = "50") int tamano) {
		return ResponseEntity.ok(webhookLogService.listar(resultado, pagina, tamano));
	}

	@PostMapping("/webhooks/{id}/reprocesar")
	public ResponseEntity<WebhookResponse> reprocesar(@AuthenticationPrincipal UserPrincipal principal,
			@PathVariable Long id) {
		return ResponseEntity.ok(webhookLogService.reprocesar(principal.getId(), id));
	}

	private static Instant inicio(LocalDate dia) {
		return dia == null ? null : dia.atStartOfDay(ZONA).toInstant();
	}

	/** El dia "hasta" entra completo: el limite es el inicio del dia siguiente. */
	private static Instant fin(LocalDate dia) {
		return dia == null ? null : dia.plusDays(1).atStartOfDay(ZONA).toInstant();
	}
}
