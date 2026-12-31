package com.hotel.reservas;

import java.time.LocalDate;
import java.util.Map;

import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.Test;

import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;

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

	/**
	 * Ana paga por una instancia mientras Luis intenta quedarse la habitacion por la otra, justo cuando vence
	 * el plazo. Gane quien gane, la habitacion es de uno solo y no se cobra a quien la pierde.
	 */
	@Test
	void pagarYVencerALaVezDejaUnSoloDuenio() throws Exception {
		try (var una = arrancar(); var otra = arrancar()) {
			Api[] instancias = { api(una), api(otra) };
			JdbcClient jdbc = una.getBean(JdbcClient.class);
			String ana = instancias[0].cliente("ana");
			String luis = instancias[0].cliente("luis");
			LocalDate entrada = LocalDate.now().plusDays(30);
			int ganaAna = 0;
			int rondas = 40;

			for (int ronda = 0; ronda < rondas; ronda++) {
				long habitacion = instancias[0].habitacionNueva();
				long id = instancias[0].reservar(ana, habitacion, entrada, entrada.plusDays(2))
					.cuerpo()
					.get("id")
					.asLong();
				// El plazo cae en un punto distinto de la rafaga en cada ronda.
				jdbc.sql("UPDATE reserva SET vence_en = clock_timestamp() + ? * interval '1 millisecond' WHERE id = ?")
					.param(ronda * 5)
					.param(id)
					.update();

				Map<Integer, Integer> codigos = Rafaga.lanzar(12, i -> i % 3 == 0 ? instancias[i % 2].pagar(ana, id, "APROBADO")
						: instancias[i % 2].reservar(luis, habitacion, entrada, entrada.plusDays(2)));
				// Un 500 delataria que la restriccion tuvo que frenar un pago fuera de plazo.
				assertThat(codigos.keySet()).as("ronda %d", ronda).isSubsetOf(200, 201, 409);
				instancias[1].reservar(luis, habitacion, entrada, entrada.plusDays(2));

				var activas = jdbc
					.sql("SELECT id FROM reserva WHERE habitacion_id = ? AND estado IN ('PENDIENTE', 'CONFIRMADA')")
					.param(habitacion)
					.query(Long.class)
					.list();
				long cobros = jdbc.sql("SELECT count(*) FROM pago WHERE reserva_id = ?")
					.param(id)
					.query(Long.class)
					.single();
				boolean esDeAna = activas.contains(id);
				assertThat(activas).as("ronda %d", ronda).hasSize(1);
				assertThat(cobros).as("ronda %d", ronda).isEqualTo(esDeAna ? 1 : 0);
				ganaAna += esDeAna ? 1 : 0;
			}

			// Si siempre ganara la misma persona, no se estaria probando la carrera.
			System.out.printf("Carrera: Ana paga a tiempo %d de %d veces%n", ganaAna, rondas);
			assertThat(ganaAna).isBetween(1, rondas - 1);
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
