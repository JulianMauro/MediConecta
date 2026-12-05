package com.mediconecta.web;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.jms.JmsException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;


/**
 * Todos los errores de la API salen en un solo formato: Problem Details (RFC 9457), con tipo
 * application/problem+json. "detail" es el motivo que se le muestra al usuario.
 *
 * La clase base ya traduce los errores propios de Spring y los ResponseStatusException; aca se
 * ajustan los textos y se agregan los que no contempla.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

	/** Copia de "detail" para los clientes anteriores a Problem Details. El RFC permite campos extra. */
	static final String MENSAJE = "message";

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	/** Errores de @Valid en los DTO de entrada: se muestra el primero, alcanza para que el usuario entienda que corregir. */
	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		String mensaje = ex.getBindingResult().getFieldErrors().stream()
				.findFirst()
				.map(FieldError::getDefaultMessage)
				.orElse("datos invalidos");
		return responder(ex, headers, status, mensaje, request);
	}

	@Override
	protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		return responder(ex, headers, status, "el cuerpo del pedido no es un JSON valido", request);
	}

	/** Archivo mas grande que spring.servlet.multipart.max-file-size (ej. una migracion). */
	@Override
	protected ResponseEntity<Object> handleMaxUploadSizeExceededException(MaxUploadSizeExceededException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		return responder(ex, headers, status, "el archivo supera el tamano maximo permitido: dividilo en varios", request);
	}

	@Override
	protected ResponseEntity<Object> handleNoResourceFoundException(NoResourceFoundException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		return responder(ex, headers, status, "no existe esa direccion", request);
	}

	/** Dos operaciones a la vez sobre lo mismo: la base rechazo la segunda. */
	@ExceptionHandler(DataIntegrityViolationException.class)
	public ResponseEntity<Object> manejarConflictoDeDatos(DataIntegrityViolationException ex, WebRequest request) {
		log.warn("conflicto de datos: {}", ex.getClass().getSimpleName());
		return responder(ex, new HttpHeaders(), HttpStatus.CONFLICT,
				"los datos chocan con algo que ya existe: actualiza la pagina y proba de nuevo", request);
	}

	/** Dos ediciones en el mismo instante sobre algo con version (ver Estacion): gana la primera. */
	@ExceptionHandler(OptimisticLockingFailureException.class)
	public ResponseEntity<Object> manejarEdicionSimultanea(OptimisticLockingFailureException ex, WebRequest request) {
		return responder(ex, new HttpHeaders(), HttpStatus.PRECONDITION_FAILED,
				"otra persona lo modifico al mismo tiempo: actualiza la pagina y proba de nuevo", request);
	}

	@ExceptionHandler(JmsException.class)
	public ResponseEntity<Object> manejarBrokerCaido(JmsException ex, WebRequest request) {
		log.warn("broker sin respuesta: {}", ex.getMessage());
		return responder(ex, new HttpHeaders(), HttpStatus.SERVICE_UNAVAILABLE,
				"el servicio de mensajes no responde: proba de nuevo en unos minutos", request);
	}

	/** Los resuelve Spring Security (401 o 403, ver SecurityConfig): sin esto caerian en el 500 de abajo. */
	@ExceptionHandler({ AccessDeniedException.class, AuthenticationException.class })
	public void dejarPasarSeguridad(RuntimeException ex) {
		throw ex;
	}

	/** Lo inesperado: el detalle queda en el log y nunca viaja al cliente. */
	@ExceptionHandler(Exception.class)
	public ResponseEntity<Object> manejarInesperado(Exception ex, WebRequest request) {
		log.error("error inesperado", ex);
		return responder(ex, new HttpHeaders(), HttpStatus.INTERNAL_SERVER_ERROR,
				"hubo un error interno: proba de nuevo en unos minutos", request);
	}

	private ResponseEntity<Object> responder(Exception ex, HttpHeaders headers, HttpStatusCode status, String detalle,
			WebRequest request) {
		return handleExceptionInternal(ex, ProblemDetail.forStatusAndDetail(status, detalle), headers, status, request);
	}

	@Override
	protected ResponseEntity<Object> createResponseEntity(Object body, HttpHeaders headers, HttpStatusCode status,
			WebRequest request) {
		if (body instanceof ProblemDetail problema) {
			problema.setProperty(MENSAJE, problema.getDetail() != null ? problema.getDetail() : problema.getTitle());
		}
		return super.createResponseEntity(body, headers, status, request);
	}
}
