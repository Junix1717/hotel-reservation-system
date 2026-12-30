package com.hotel.reservas.seguridad;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.jwt")
public record JwtPropiedades(String secreto, Duration duracion) {

	public JwtPropiedades {
		if (secreto == null || secreto.getBytes(StandardCharsets.UTF_8).length < 32) {
			throw new IllegalArgumentException("JWT_SECRET debe tener al menos 32 bytes");
		}
	}

}
