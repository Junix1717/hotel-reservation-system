package com.hotel.reservas.habitacion;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.hotel.reservas.error.NegocioException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/habitaciones")
class HabitacionController {

	private final HabitacionRepository habitaciones;

	HabitacionController(HabitacionRepository habitaciones) {
		this.habitaciones = habitaciones;
	}

	@GetMapping("/disponibles")
	List<HabitacionRespuesta> disponibles(@RequestParam LocalDate entrada, @RequestParam LocalDate salida,
			@RequestParam(defaultValue = "1") int capacidad) {
		if (!entrada.isBefore(salida)) {
			throw new NegocioException(HttpStatus.BAD_REQUEST, "La salida debe ser posterior a la entrada");
		}
		return habitaciones.buscarDisponibles(entrada, salida, capacidad)
			.stream()
			.map(HabitacionRespuesta::de)
			.toList();
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	HabitacionRespuesta crear(@Valid @RequestBody HabitacionPeticion p) {
		return HabitacionRespuesta
			.de(habitaciones.save(new Habitacion(p.numero(), p.tipo(), p.capacidad(), p.precioNoche())));
	}

	record HabitacionPeticion(@NotBlank @Size(max = 10) String numero, @NotBlank @Size(max = 50) String tipo,
			@NotNull @Positive Integer capacidad,
			@NotNull @PositiveOrZero @Digits(integer = 8, fraction = 2) BigDecimal precioNoche) {
	}

	record HabitacionRespuesta(Long id, String numero, String tipo, int capacidad, BigDecimal precioNoche) {

		static HabitacionRespuesta de(Habitacion h) {
			return new HabitacionRespuesta(h.getId(), h.getNumero(), h.getTipo(), h.getCapacidad(),
					h.getPrecioNoche());
		}

	}

}
