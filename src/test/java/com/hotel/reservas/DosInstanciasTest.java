package com.hotel.reservas;

import java.time.LocalDate;
import java.util.Map;

import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.Test;

import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;

/** Dos aplicaciones independientes, cada una con su pool y su puerto, sobre la misma base de datos. */
class DosInstanciasTest {

	@Test
	void cincuentaSolicitudesRepartidasEntreDosInstanciasDanUnaReserva() throws Exception {
		try (var una = arrancar(); var otra = arrancar()) {
			Api[] instancias = { api(una), api(otra) };
			long habitacion = instancias[0].habitacionNueva();
			// El token emitido por una instancia vale en la otra: comparten el secreto.
			String ana = instancias[0].cliente("ana");
			LocalDate entrada = LocalDate.now().plusDays(30);

			Map<Integer, Integer> codigos = Rafaga.lanzar(50,
					i -> instancias[i % 2].reservar(ana, habitacion, entrada, entrada.plusDays(2)));

			assertThat(codigos).isEqualTo(Map.of(201, 1, 409, 49));
			assertThat(rechazadasPorRestriccion(una) + rechazadasPorRestriccion(otra)).isZero();
		}
	}

	private static ConfigurableApplicationContext arrancar() {
		var pg = Postgres.CONTENEDOR;
		return new SpringApplicationBuilder(ReservasApplication.class).run("--server.port=0",
				"--spring.datasource.url=" + pg.getJdbcUrl(), "--spring.datasource.username=" + pg.getUsername(),
				"--spring.datasource.password=" + pg.getPassword());
	}

	private static Api api(ConfigurableApplicationContext contexto) {
		return new Api(contexto.getEnvironment().getRequiredProperty("local.server.port", Integer.class));
	}

	private static double rechazadasPorRestriccion(ConfigurableApplicationContext contexto) {
		return contexto.getBean(MeterRegistry.class)
			.get("reservas.rechazadas")
			.tag("motivo", "restriccion")
			.counter()
			.count();
	}

}
