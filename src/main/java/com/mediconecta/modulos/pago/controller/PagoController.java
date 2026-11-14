package com.mediconecta.modulos.pago.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.mediconecta.modulos.pago.dto.PagoConfirmarRequest;
import com.mediconecta.modulos.pago.dto.PagoResponse;
import com.mediconecta.modulos.pago.mercadopago.MercadoPagoService;
import com.mediconecta.modulos.pago.service.PagoService;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;
import com.mediconecta.seguridad.UserPrincipal;

import jakarta.validation.Valid;


@RestController
@RequestMapping("/api/pagos")
public class PagoController {

	private final PagoService pagoService;
	private final MercadoPagoService mercadoPagoService;
	private final UsuarioRepository usuarioRepository;

	public PagoController(PagoService pagoService, MercadoPagoService mercadoPagoService,
			UsuarioRepository usuarioRepository) {
		this.pagoService = pagoService;
		this.mercadoPagoService = mercadoPagoService;
		this.usuarioRepository = usuarioRepository;
	}

	@GetMapping
	public ResponseEntity<List<PagoResponse>> listarPropios(@AuthenticationPrincipal UserPrincipal principal) {
		return ResponseEntity.ok(pagoService.listarPropios(principal.getId()));
	}

	@GetMapping("/{id}")
	public ResponseEntity<PagoResponse> obtener(@AuthenticationPrincipal UserPrincipal principal,
			@PathVariable Long id) {
		return ResponseEntity.ok(pagoService.obtener(usuarioActual(principal), id));
	}

	/**
	 * Confirmacion manual: solo existe en modo simulado (sin MP_ACCESS_TOKEN). Con Mercado
	 * Pago activo un pago se confirma unicamente cuando MP lo aprueba; si este endpoint
	 * quedara abierto, cualquiera se marcaria su propio pago como PAGADO sin pagar.
	 * Soporte tiene su propio camino (con motivo y auditoria) en SoporteController.
	 */
	@PostMapping("/{id}/confirmar")
	public ResponseEntity<PagoResponse> confirmar(@AuthenticationPrincipal UserPrincipal principal,
			@PathVariable Long id, @Valid @RequestBody PagoConfirmarRequest request) {
		if (mercadoPagoService.habilitado()) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN,
					"el pago se confirma solo cuando Mercado Pago lo aprueba: pagalo desde el checkout");
		}
		return ResponseEntity.ok(pagoService.confirmar(usuarioActual(principal), id, request.referenciaPasarela()));
	}

	@PostMapping("/{id}/rechazar")
	public ResponseEntity<PagoResponse> rechazar(@AuthenticationPrincipal UserPrincipal principal,
			@PathVariable Long id) {
		return ResponseEntity.ok(pagoService.rechazar(usuarioActual(principal), id));
	}

	private Usuario usuarioActual(UserPrincipal principal) {
		return usuarioRepository.findById(principal.getId())
				.orElseThrow(() -> new IllegalStateException("usuario autenticado no encontrado"));
	}
}
