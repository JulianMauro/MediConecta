package com.mediconecta.web;

import java.time.Instant;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Chequeo publico de vida de la API (permitido sin token en SecurityConfig: /api/ping). */
@RestController
public class PingController {

	@GetMapping("/api/ping")
	public Map<String, Object> ping() {
		return Map.of("status", "ok", "timestamp", Instant.now().toString());
	}
}
