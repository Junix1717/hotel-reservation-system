package com.hotel.reservas.reserva;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;

@Entity
class Pago {

	enum Estado {
		APROBADO, RECHAZADO, REEMBOLSADO
	}

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	private Reserva reserva;

	private BigDecimal importe;

	@Enumerated(EnumType.STRING)
	private Estado estado;

	private Instant creadoEn;

	protected Pago() {
	}

	Pago(Reserva reserva, Estado estado, Instant creadoEn) {
		this.reserva = reserva;
		this.importe = reserva.getPrecioTotal();
		this.estado = estado;
		this.creadoEn = creadoEn;
	}

}
