package com.mediconecta.web.idempotencia;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import com.mediconecta.seguridad.UserPrincipal;
import com.mediconecta.web.Problema;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;


/**
 * Header Idempotency-Key en los POST. Si un cliente no sabe si su pedido llego (se corto la red,
 * doble clic) puede repetirlo con la misma clave: se ejecuta una sola vez y las demas reciben la
 * misma respuesta.
 *
 * Corre despues de la seguridad, porque la clave es de cada usuario. Vale para toda la API sin
 * tocar los controllers. Solo se guardan las respuestas correctas: un error se puede reintentar.
 */
@Component
public class IdempotenciaFilter extends OncePerRequestFilter {

	static final String CLAVE = "Idempotency-Key";
	static final String REPETIDA = "Idempotency-Replayed";
	private static final int MAXIMO_CLAVE = 100;

	private final PedidosIdempotentes pedidos;

	public IdempotenciaFilter(PedidosIdempotentes pedidos) {
		this.pedidos = pedidos;
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		String tipo = request.getContentType();
		return !"POST".equals(request.getMethod()) || request.getHeader(CLAVE) == null
				|| (tipo != null && tipo.startsWith(MediaType.MULTIPART_FORM_DATA_VALUE));
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		Authentication auth = SecurityContextHolder.getContext().getAuthentication();
		if (auth == null || !(auth.getPrincipal() instanceof UserPrincipal usuario)) {
			chain.doFilter(request, response);
			return;
		}
		String clave = request.getHeader(CLAVE);
		if (clave.isBlank() || clave.length() > MAXIMO_CLAVE) {
			Problema.escribir(request, response, HttpStatus.BAD_REQUEST,
					CLAVE + " tiene que tener entre 1 y " + MAXIMO_CLAVE + " caracteres");
			return;
		}

		byte[] cuerpo = request.getInputStream().readAllBytes();
		String id = sha256((usuario.getId() + "|" + request.getRequestURI() + "|" + clave).getBytes(StandardCharsets.UTF_8));
		String huella = sha256(cuerpo);

		Optional<PedidoIdempotente> anterior;
		try {
			anterior = pedidos.reservar(id, huella);
		} catch (DataIntegrityViolationException e) {
			enCurso(request, response);
			return;
		}
		if (anterior.isPresent()) {
			repetir(anterior.get(), huella, request, response);
			return;
		}
		procesar(id, new PedidoReleible(request, cuerpo), response, chain);
	}

	private void procesar(String id, HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		ContentCachingResponseWrapper copia = new ContentCachingResponseWrapper(response);
		boolean guardada = false;
		try {
			chain.doFilter(request, copia);
			String cuerpo = new String(copia.getContentAsByteArray(), StandardCharsets.UTF_8);
			if (HttpStatus.valueOf(copia.getStatus()).is2xxSuccessful() && cuerpo.length() <= PedidoIdempotente.MAXIMO_CUERPO) {
				pedidos.completar(id, copia.getStatus(), copia.getContentType(), cuerpo);
				guardada = true;
			}
		} finally {
			if (!guardada) {
				pedidos.liberar(id);
			}
			copia.copyBodyToResponse();
		}
	}

	private static void repetir(PedidoIdempotente anterior, String huella, HttpServletRequest request,
			HttpServletResponse response) throws IOException {
		if (!anterior.getHuella().equals(huella)) {
			Problema.escribir(request, response, HttpStatus.UNPROCESSABLE_ENTITY,
					"esa " + CLAVE + " ya se uso con otros datos");
		} else if (anterior.getEstado() == null) {
			enCurso(request, response);
		} else {
			response.setStatus(anterior.getEstado());
			response.setHeader(REPETIDA, "true");
			response.setContentType(anterior.getTipoContenido());
			response.setCharacterEncoding(StandardCharsets.UTF_8.name());
			response.getWriter().write(anterior.getCuerpo());
		}
	}

	private static void enCurso(HttpServletRequest request, HttpServletResponse response) throws IOException {
		Problema.escribir(request, response, HttpStatus.CONFLICT, "ese pedido todavia se esta procesando");
	}

	private static String sha256(byte[] datos) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(datos));
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	/** El cuerpo de un pedido se lee una sola vez: aca ya se leyo, y el controller lo necesita. */
	private static final class PedidoReleible extends HttpServletRequestWrapper {

		private final byte[] cuerpo;

		private PedidoReleible(HttpServletRequest request, byte[] cuerpo) {
			super(request);
			this.cuerpo = cuerpo;
		}

		@Override
		public ServletInputStream getInputStream() {
			ByteArrayInputStream datos = new ByteArrayInputStream(cuerpo);
			return new ServletInputStream() {
				@Override
				public int read() {
					return datos.read();
				}

				@Override
				public boolean isFinished() {
					return datos.available() == 0;
				}

				@Override
				public boolean isReady() {
					return true;
				}

				@Override
				public void setReadListener(ReadListener listener) {
					throw new UnsupportedOperationException("el pedido ya esta leido");
				}
			};
		}
	}
}
