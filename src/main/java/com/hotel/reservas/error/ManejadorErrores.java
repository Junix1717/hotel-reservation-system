package com.hotel.reservas.error;

import java.sql.SQLException;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Todos los errores salen como application/problem+json (RFC 9457). */
@RestControllerAdvice
class ManejadorErrores extends ResponseEntityExceptionHandler {

	private static final String UNICIDAD = "23505";

	@ExceptionHandler
	ProblemDetail negocio(NegocioException e) {
		return ProblemDetail.forStatusAndDetail(e.getEstado(), e.getMessage());
	}

	/** Dos altas simultaneas con el mismo email o numero de habitacion. */
	@ExceptionHandler
	ProblemDetail integridad(DataIntegrityViolationException e) {
		if (e.getMostSpecificCause() instanceof SQLException sql && UNICIDAD.equals(sql.getSQLState())) {
			return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "Ya existe un registro con esos datos");
		}
		throw e;
	}

	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException e,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		Map<String, String> errores = new TreeMap<>();
		e.getBindingResult()
			.getFieldErrors()
			.forEach(f -> errores.putIfAbsent(f.getField(), String.valueOf(f.getDefaultMessage())));
		ProblemDetail cuerpo = ProblemDetail.forStatusAndDetail(status, "Hay campos no válidos");
		cuerpo.setProperty("errores", errores);
		return handleExceptionInternal(e, cuerpo, headers, status, request);
	}

}
