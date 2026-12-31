package com.hotel.reservas.seguridad;

import java.nio.charset.StandardCharsets;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration(proxyBeanMethods = false)
class SeguridadConfig {

	@Bean
	SecurityFilterChain filtros(HttpSecurity http) throws Exception {
		return http
			// Sin cookies ni sesion: el token viaja en Authorization, asi que CSRF no aplica.
			.csrf(AbstractHttpConfigurer::disable)
			.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.authorizeHttpRequests(a -> a.requestMatchers(HttpMethod.POST, "/auth/registro", "/auth/login")
				.permitAll()
				.requestMatchers(HttpMethod.GET, "/habitaciones/disponibles")
				.permitAll()
				.requestMatchers(HttpMethod.GET, "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**")
				.permitAll()
				// El gateway no publica /actuator; solo es accesible desde la red interna.
				.requestMatchers("/actuator/health/**", "/actuator/prometheus", "/error")
				.permitAll()
				.requestMatchers("/habitaciones/**")
				.hasRole("ADMIN")
				.anyRequest()
				.authenticated())
			.oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(conversorDeRoles())))
			.build();
	}

	private static JwtAuthenticationConverter conversorDeRoles() {
		JwtGrantedAuthoritiesConverter roles = new JwtGrantedAuthoritiesConverter();
		roles.setAuthoritiesClaimName("rol");
		roles.setAuthorityPrefix("ROLE_");
		JwtAuthenticationConverter conversor = new JwtAuthenticationConverter();
		conversor.setJwtGrantedAuthoritiesConverter(roles);
		return conversor;
	}

	@Bean
	PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

	@Bean
	JwtEncoder jwtEncoder(JwtPropiedades jwt) {
		return new NimbusJwtEncoder(new ImmutableSecret<>(clave(jwt)));
	}

	@Bean
	JwtDecoder jwtDecoder(JwtPropiedades jwt) {
		return NimbusJwtDecoder.withSecretKey(clave(jwt)).macAlgorithm(MacAlgorithm.HS256).build();
	}

	private static SecretKey clave(JwtPropiedades jwt) {
		return new SecretKeySpec(jwt.secreto().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
	}

}
