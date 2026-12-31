package com.hotel.reservas;

import java.util.List;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class OpenApiConfig {

	/** Todo exige token salvo los endpoints marcados con @SecurityRequirements vacio. */
	@Bean
	OpenAPI documentacion() {
		return new OpenAPI()
			.info(new Info().title("Reservas de hotel")
				.version("1.0")
				.description("""
						Nunca vende la misma habitación dos veces, aunque la pidan a la vez.

						Para probarla: crea una cuenta en `/auth/registro`, inicia sesión en `/auth/login`, \
						pulsa **Authorize** y pega el token."""))
			// Relativa, para que las pruebas pasen por el gateway y no por la direccion interna.
			.servers(List.of(new Server().url("/")))
			.components(new Components().addSecuritySchemes("token",
					new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
			.addSecurityItem(new SecurityRequirement().addList("token"));
	}

}
