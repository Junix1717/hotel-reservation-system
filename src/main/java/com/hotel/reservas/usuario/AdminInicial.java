package com.hotel.reservas.usuario;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Crea el primer ADMIN. ON CONFLICT lo hace seguro si varias instancias arrancan a la vez. */
@Component
class AdminInicial implements ApplicationRunner {

	private final JdbcClient jdbc;

	private final PasswordEncoder encoder;

	private final String email;

	private final String password;

	AdminInicial(JdbcClient jdbc, PasswordEncoder encoder, @Value("${app.admin.email}") String email,
			@Value("${app.admin.password}") String password) {
		this.jdbc = jdbc;
		this.encoder = encoder;
		this.email = email;
		this.password = password;
	}

	@Override
	public void run(ApplicationArguments args) {
		if (email.isBlank() || password.isBlank()) {
			return;
		}
		jdbc.sql("""
				INSERT INTO usuario (nombre, email, password_hash, rol)
				VALUES ('Administrador', :email, :hash, 'ADMIN')
				ON CONFLICT (email) DO NOTHING
				""")
			.param("email", AuthService.normalizar(email))
			.param("hash", encoder.encode(password))
			.update();
	}

}
