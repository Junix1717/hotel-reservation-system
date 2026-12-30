package com.hotel.reservas.reserva;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

import com.hotel.reservas.habitacion.Habitacion;
import com.hotel.reservas.usuario.Usuario;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;

@Entity
public class Reserva {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	private Habitacion habitacion;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	private Usuario usuario;

	private LocalDate entrada;

	private LocalDate salida;

	private BigDecimal precioTotal;

	@Enumerated(EnumType.STRING)
	private EstadoReserva estado;

	private Instant creadaEn;

	protected Reserva() {
	}

	Reserva(Habitacion habitacion, Usuario usuario, LocalDate entrada, LocalDate salida) {
		this.habitacion = habitacion;
		this.usuario = usuario;
		this.entrada = entrada;
		this.salida = salida;
		this.precioTotal = habitacion.getPrecioNoche()
			.multiply(BigDecimal.valueOf(ChronoUnit.DAYS.between(entrada, salida)));
		this.estado = EstadoReserva.CONFIRMADA;
		this.creadaEn = Instant.now();
	}

	void cancelar() {
		this.estado = EstadoReserva.CANCELADA;
	}

	public Long getId() {
		return id;
	}

	public Habitacion getHabitacion() {
		return habitacion;
	}

	public Usuario getUsuario() {
		return usuario;
	}

	public LocalDate getEntrada() {
		return entrada;
	}

	public LocalDate getSalida() {
		return salida;
	}

	public BigDecimal getPrecioTotal() {
		return precioTotal;
	}

	public EstadoReserva getEstado() {
		return estado;
	}

	public Instant getCreadaEn() {
		return creadaEn;
	}

}
