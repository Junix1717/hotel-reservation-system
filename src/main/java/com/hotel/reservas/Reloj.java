package com.hotel.reservas;

import java.time.Instant;
import java.time.OffsetDateTime;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * La hora de PostgreSQL, unica para todas las instancias. Se usa clock_timestamp() y no now(), que devuelve
 * el inicio de la transaccion: tras esperar un bloqueo seria una hora pasada.
 */
@Component
public class Reloj {

	private final JdbcClient jdbc;

	Reloj(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	public Instant ahora() {
		return jdbc.sql("SELECT clock_timestamp()").query(OffsetDateTime.class).single().toInstant();
	}

}
