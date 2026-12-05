package com.mediconecta.web;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.json.JsonMapper;


/**
 * Escribe un error en formato Problem Details (RFC 9457) desde un filtro de seguridad, donde
 * todavia no actua GlobalExceptionHandler: sin token (401), sin permiso (403), fuerza bruta (429).
 */
public final class Problema {

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private Problema() {
	}

	public static void escribir(HttpServletRequest request, HttpServletResponse response, HttpStatus estado,
			String detalle) throws IOException {
		Map<String, Object> cuerpo = new LinkedHashMap<>();
		cuerpo.put("type", "about:blank");
		cuerpo.put("title", estado.getReasonPhrase());
		cuerpo.put("status", estado.value());
		cuerpo.put("detail", detalle);
		cuerpo.put("instance", request.getRequestURI());
		cuerpo.put(GlobalExceptionHandler.MENSAJE, detalle);

		response.setStatus(estado.value());
		response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
		response.setCharacterEncoding(StandardCharsets.UTF_8.name());
		response.getWriter().write(JSON.writeValueAsString(cuerpo));
	}
}
