package com.hotel.reservas.reserva;

import com.hotel.reservas.error.NegocioException;

import org.springframework.http.HttpStatus;

class HabitacionOcupadaException extends NegocioException {

	HabitacionOcupadaException() {
		super(HttpStatus.CONFLICT, "La habitación ya está reservada en esas fechas");
	}

}
