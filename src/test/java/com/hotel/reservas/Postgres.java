package com.hotel.reservas;

import org.testcontainers.postgresql.PostgreSQLContainer;

/** Un PostgreSQL real compartido por todas las pruebas; Testcontainers lo elimina al terminar. */
final class Postgres {

	static final PostgreSQLContainer CONTENEDOR = new PostgreSQLContainer("postgres:17-alpine");

	static {
		CONTENEDOR.start();
	}

	private Postgres() {
	}

}
