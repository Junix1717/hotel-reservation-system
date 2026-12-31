package com.hotel.reservas.habitacion;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.hotel.reservas.Reloj;
import com.hotel.reservas.error.NegocioException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "2. Habitaciones")
@RestController
@RequestMapping("/habitaciones")
class HabitacionController {

	private final HabitacionRepository habitaciones;

	private final Reloj reloj;

	HabitacionController(HabitacionRepository habitaciones, Reloj reloj) {
		this.habitaciones = habitaciones;
		this.reloj = reloj;
	}

	@Operation(summary = "Busca habitaciones libres")
	@SecurityRequirements
	@ApiResponse(responseCode = "200", description = "Habitaciones libres en todas esas noches")
	@ApiResponse(responseCode = "400", description = "Fechas no válidas",
			content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
	@GetMapping("/disponibles")
	List<HabitacionRespuesta> disponibles(
			@Parameter(example = "2030-07-01") @RequestParam LocalDate entrada,
			@Parameter(example = "2030-07-04") @RequestParam LocalDate salida,
			@RequestParam(defaultValue = "1") int capacidad) {
		if (!entrada.isBefore(salida)) {
			throw new NegocioException(HttpStatus.BAD_REQUEST, "La salida debe ser posterior a la entrada");
		}
		return habitaciones.buscarDisponibles(entrada, salida, capacidad, reloj.ahora())
			.stream()
			.map(HabitacionRespuesta::de)
			.toList();
	}

	@Operation(summary = "Da de alta una habitación (solo ADMIN)")
	@ApiResponse(responseCode = "201", description = "Habitación creada")
	@ApiResponse(responseCode = "400", description = "Datos no válidos",
			content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
	@ApiResponse(responseCode = "401", description = "Falta el token o no es válido", content = @Content)
	@ApiResponse(responseCode = "403", description = "La cuenta no es ADMIN", content = @Content)
	@ApiResponse(responseCode = "409", description = "El número ya existe",
			content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	HabitacionRespuesta crear(@Valid @RequestBody HabitacionPeticion p) {
		return HabitacionRespuesta
			.de(habitaciones.save(new Habitacion(p.numero(), p.tipo(), p.capacidad(), p.precioNoche())));
	}

	record HabitacionPeticion(@Schema(example = "302") @NotBlank @Size(max = 10) String numero,
			@Schema(example = "Doble") @NotBlank @Size(max = 50) String tipo,
			@Schema(example = "2") @NotNull @Positive Integer capacidad,
			@Schema(example = "80.00") @NotNull @PositiveOrZero @Digits(integer = 8, fraction = 2) BigDecimal precioNoche) {
	}

	record HabitacionRespuesta(Long id, String numero, String tipo, int capacidad, BigDecimal precioNoche) {

		static HabitacionRespuesta de(Habitacion h) {
			return new HabitacionRespuesta(h.getId(), h.getNumero(), h.getTipo(), h.getCapacidad(),
					h.getPrecioNoche());
		}

	}

}
