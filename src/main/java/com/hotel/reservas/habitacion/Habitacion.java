package com.hotel.reservas.habitacion;

import java.math.BigDecimal;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

@Entity
public class Habitacion {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private String numero;

	private String tipo;

	private int capacidad;

	private BigDecimal precioNoche;

	protected Habitacion() {
	}

	public Habitacion(String numero, String tipo, int capacidad, BigDecimal precioNoche) {
		this.numero = numero;
		this.tipo = tipo;
		this.capacidad = capacidad;
		this.precioNoche = precioNoche;
	}

	public Long getId() {
		return id;
	}

	public String getNumero() {
		return numero;
	}

	public String getTipo() {
		return tipo;
	}

	public int getCapacidad() {
		return capacidad;
	}

	public BigDecimal getPrecioNoche() {
		return precioNoche;
	}

}
