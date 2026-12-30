package com.hotel.reservas.reserva;

import java.math.BigDecimal;
import java.net.URI;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.hotel.reservas.error.NegocioException;
import com.hotel.reservas.reserva.ReservaService.Solicitante;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.validation.Valid;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotNull;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/reservas")
class ReservaController {

	private static final String VIOLACION_DE_EXCLUSION = "23P01";

	private final ReservaService servicio;

	private final Counter creadas;

	private final Counter rechazadasPorBloqueo;

	/** Si sube de cero, algo se salto el bloqueo y lo freno la restriccion de PostgreSQL. */
	private final Counter rechazadasPorRestriccion;

	ReservaController(ReservaService servicio, MeterRegistry metricas) {
		this.servicio = servicio;
		this.creadas = metricas.counter("reservas.creadas");
		this.rechazadasPorBloqueo = metricas.counter("reservas.rechazadas", "motivo", "bloqueo");
		this.rechazadasPorRestriccion = metricas.counter("reservas.rechazadas", "motivo", "restriccion");
	}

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

	@GetMapping
	List<ReservaRespuesta> listar(@AuthenticationPrincipal Jwt jwt, Pageable pagina) {
		return servicio.listar(solicitante(jwt), pagina).stream().map(ReservaRespuesta::de).toList();
	}

	@GetMapping("/{id}")
	ReservaRespuesta consultar(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
		return ReservaRespuesta.de(servicio.consultar(solicitante(jwt), id));
	}

	@PostMapping("/{id}/cancelar")
	ReservaRespuesta cancelar(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
		return ReservaRespuesta.de(servicio.cancelar(solicitante(jwt), id));
	}

	private static Solicitante solicitante(Jwt jwt) {
		return new Solicitante(Long.valueOf(jwt.getSubject()), "ADMIN".equals(jwt.getClaimAsString("rol")));
	}

	record ReservaPeticion(@NotNull Long habitacionId, @NotNull @FutureOrPresent LocalDate entrada,
			@NotNull LocalDate salida) {
	}

	record ReservaRespuesta(Long id, Long habitacionId, String habitacion, LocalDate entrada, LocalDate salida,
			BigDecimal precioTotal, EstadoReserva estado, Instant creadaEn) {

		static ReservaRespuesta de(Reserva r) {
			return new ReservaRespuesta(r.getId(), r.getHabitacion().getId(), r.getHabitacion().getNumero(),
					r.getEntrada(), r.getSalida(), r.getPrecioTotal(), r.getEstado(), r.getCreadaEn());
		}

	}

}
