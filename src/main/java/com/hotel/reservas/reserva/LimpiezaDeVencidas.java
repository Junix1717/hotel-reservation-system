package com.hotel.reservas.reserva;

import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Marca las retenciones caducadas para que se vean como tales. No hace falta para liberar la habitacion:
 * eso ya lo hace quien reserva despues. Todas las instancias la ejecutan sin estorbarse.
 */
@EnableScheduling
@Configuration(proxyBeanMethods = false)
public class LimpiezaDeVencidas {

	private final JdbcClient jdbc;

	LimpiezaDeVencidas(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** SKIP LOCKED: si alguien esta pagando esa reserva, no se espera ni se toca. */
	@Scheduled(initialDelayString = "${app.pagos.limpieza}", fixedDelayString = "${app.pagos.limpieza}")
	public int limpiar() {
		return jdbc.sql("""
				UPDATE reserva SET estado = 'VENCIDA'
				WHERE id IN (
				    SELECT id FROM reserva
				    WHERE estado = 'PENDIENTE' AND vence_en <= clock_timestamp()
				    FOR UPDATE SKIP LOCKED)
				""").update();
	}

}
