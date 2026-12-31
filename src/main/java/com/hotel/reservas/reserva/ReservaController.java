package com.hotel.reservas.reserva;

import java.math.BigDecimal;
import java.net.URI;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.hotel.reservas.error.NegocioException;
import com.hotel.reservas.reserva.ReservaService.Solicitante;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotNull;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "3. Reservas")
@ApiResponse(responseCode = "401", description = "Falta el token o no es válido", content = @Content)
@RestController
@RequestMapping("/reservas")
class ReservaController {

	private static final String VIOLACION_DE_EXCLUSION = "23P01";

	private final ReservaService servicio;

	private final Counter creadas;

	private final Counter rechazadasPorBloqueo;

	/** Si sube de cero, algo se salto el bloqueo y lo freno la restriccion de PostgreSQL. */
	private final Counter rechazadasPorRestriccion;

	private final Counter pagosAprobados;

	private final Counter pagosRechazados;

	ReservaController(ReservaService servicio, MeterRegistry metricas) {
		this.servicio = servicio;
		this.creadas = metricas.counter("reservas.creadas");
		this.rechazadasPorBloqueo = metricas.counter("reservas.rechazadas", "motivo", "bloqueo");
		this.rechazadasPorRestriccion = metricas.counter("reservas.rechazadas", "motivo", "restriccion");
		this.pagosAprobados = metricas.counter("pagos", "resultado", "aprobado");
		this.pagosRechazados = metricas.counter("pagos", "resultado", "rechazado");
	}

	@Operation(summary = "Retiene una habitación mientras se paga",
			description = "Si varias personas piden la misma habitación a la vez, solo una recibe 201.")
	@ApiResponse(responseCode = "201", description = "Habitación retenida, pendiente de pago")
	@ApiResponse(responseCode = "400", description = "Datos no válidos",
			content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
	@ApiResponse(responseCode = "404", description = "La habitación no existe",
			content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
	@ApiResponse(responseCode = "409", description = "La habitación ya está reservada en esas fechas",
			content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
	@PostMapping
	ResponseEntity<ReservaRespuesta> crear(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ReservaPeticion p) {
		if (!p.entrada().isBefore(p.salida())) {
			throw new NegocioException(HttpStatus.BAD_REQUEST, "La salida debe ser posterior a la entrada");
		}
		try {
			Reserva r = servicio.crear(solicitante(jwt).id(), p.habitacionId(), p.entrada(), p.salida());
			creadas.increment();
			return ResponseEntity.created(URI.create("/reservas/" + r.getId())).body(ReservaRespuesta.de(r));
		}
		catch (HabitacionOcupadaException e) {
			rechazadasPorBloqueo.increment();
			throw e;
		}
		catch (DataIntegrityViolationException e) {
			if (e.getMostSpecificCause() instanceof SQLException sql
					&& VIOLACION_DE_EXCLUSION.equals(sql.getSQLState())) {
				rechazadasPorRestriccion.increment();
				throw new HabitacionOcupadaException();
			}
			throw e;
		}
	}

	@Operation(summary = "Lista tus reservas; un ADMIN ve todas")
	@ApiResponse(responseCode = "200", description = "De la más reciente a la más antigua")
	@Parameter(name = "page", in = ParameterIn.QUERY, description = "Página, desde 0",
			schema = @Schema(type = "integer", defaultValue = "0"))
	@Parameter(name = "size", in = ParameterIn.QUERY, description = "Reservas por página, hasta 100",
			schema = @Schema(type = "integer", defaultValue = "20"))
	@GetMapping
	List<ReservaRespuesta> listar(@AuthenticationPrincipal Jwt jwt, @Parameter(hidden = true) Pageable pagina) {
		return servicio.listar(solicitante(jwt), pagina).stream().map(ReservaRespuesta::de).toList();
	}

	@Operation(summary = "Consulta una reserva")
	@ApiResponse(responseCode = "200", description = "Reserva encontrada")
	@ApiResponse(responseCode = "404", description = "No existe o es de otra persona",
			content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
	@GetMapping("/{id}")
	ReservaRespuesta consultar(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
		return ReservaRespuesta.de(servicio.consultar(solicitante(jwt), id));
	}

	@Operation(summary = "Paga una reserva (simulado)",
			description = "No mueve dinero ni pide tarjeta: tú eliges si el pago se aprueba o se rechaza.")
	@ApiResponse(responseCode = "200", description = "Pago aprobado y reserva confirmada")
	@ApiResponse(responseCode = "402", description = "Pago rechazado; la habitación queda libre",
			content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
	@ApiResponse(responseCode = "404", description = "No existe o es de otra persona",
			content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
	@ApiResponse(responseCode = "409", description = "Ya está pagada, cancelada o fuera de plazo",
			content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
	@PostMapping("/{id}/pagar")
	ReservaRespuesta pagar(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
			@Valid @RequestBody PagoPeticion p) {
		boolean aprobado = p.resultado() == ResultadoSimulado.APROBADO;
		Reserva r = servicio.pagar(solicitante(jwt), id, aprobado);
		(aprobado ? pagosAprobados : pagosRechazados).increment();
		if (!aprobado) {
			// Se lanza aqui, con la transaccion ya confirmada, para que el rechazo quede guardado.
			throw new NegocioException(HttpStatus.PAYMENT_REQUIRED, "El pago se rechazó y la habitación queda libre");
		}
		return ReservaRespuesta.de(r);
	}

	@Operation(summary = "Cancela una reserva, libera las fechas y reembolsa el pago")
	@ApiResponse(responseCode = "200", description = "Reserva cancelada")
	@ApiResponse(responseCode = "404", description = "No existe o es de otra persona",
			content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
	@PostMapping("/{id}/cancelar")
	ReservaRespuesta cancelar(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
		return ReservaRespuesta.de(servicio.cancelar(solicitante(jwt), id));
	}

	private static Solicitante solicitante(Jwt jwt) {
		return new Solicitante(Long.valueOf(jwt.getSubject()), "ADMIN".equals(jwt.getClaimAsString("rol")));
	}

	record ReservaPeticion(@Schema(example = "1") @NotNull Long habitacionId,
			@Schema(example = "2030-07-01") @NotNull @FutureOrPresent LocalDate entrada,
			@Schema(example = "2030-07-04") @NotNull LocalDate salida) {
	}

	enum ResultadoSimulado {
		APROBADO, RECHAZADO
	}

	record PagoPeticion(@NotNull ResultadoSimulado resultado) {
	}

	record ReservaRespuesta(Long id, Long habitacionId, String habitacion, LocalDate entrada, LocalDate salida,
			BigDecimal precioTotal, EstadoReserva estado, Instant creadaEn,
			@Schema(description = "Solo si está pendiente de pago") Long segundosParaPagar) {

		/** Orientativo, para la cuenta atras; quien decide es el reloj de PostgreSQL. */
		private static long segundosHasta(Instant limite) {
			return Math.max(0, Duration.between(Instant.now(), limite).toSeconds());
		}

		static ReservaRespuesta de(Reserva r) {
			return new ReservaRespuesta(r.getId(), r.getHabitacion().getId(), r.getHabitacion().getNumero(),
					r.getEntrada(), r.getSalida(), r.getPrecioTotal(), r.getEstado(), r.getCreadaEn(),
					r.getEstado() == EstadoReserva.PENDIENTE ? segundosHasta(r.getVenceEn()) : null);
		}

	}

}
