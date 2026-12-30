package com.hotel.reservas.usuario;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;

import com.hotel.reservas.error.NegocioException;
import com.hotel.reservas.seguridad.JwtPropiedades;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

	private static final int MAX_BYTES_BCRYPT = 72;

	private final UsuarioRepository usuarios;

	private final PasswordEncoder encoder;

	private final JwtEncoder jwtEncoder;

	private final JwtPropiedades jwt;

	private final String hashFicticio;

	AuthService(UsuarioRepository usuarios, PasswordEncoder encoder, JwtEncoder jwtEncoder, JwtPropiedades jwt) {
		this.usuarios = usuarios;
		this.encoder = encoder;
		this.jwtEncoder = jwtEncoder;
		this.jwt = jwt;
		this.hashFicticio = encoder.encode("usuario-inexistente");
	}

	/** El registro publico siempre crea un CLIENTE. */
	Usuario registrar(String nombre, String email, String password) {
		if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES_BCRYPT) {
			throw new NegocioException(HttpStatus.BAD_REQUEST, "La contraseña es demasiado larga");
		}
		String normalizado = normalizar(email);
		if (usuarios.findByEmail(normalizado).isPresent()) {
			throw new NegocioException(HttpStatus.CONFLICT, "Ya existe una cuenta con ese email");
		}
		return usuarios.save(new Usuario(nombre.strip(), normalizado, encoder.encode(password), Rol.CLIENTE));
	}

	Token login(String email, String password) {
		Optional<Usuario> usuario = usuarios.findByEmail(normalizar(email));
		// Se compara siempre un hash para que el tiempo de respuesta no revele si el email existe.
		boolean valida = encoder.matches(password, usuario.map(Usuario::getPasswordHash).orElse(hashFicticio));
		if (usuario.isEmpty() || !valida) {
			throw new NegocioException(HttpStatus.UNAUTHORIZED, "Email o contraseña incorrectos");
		}
		Instant ahora = Instant.now();
		JwtClaimsSet claims = JwtClaimsSet.builder()
			.subject(usuario.get().getId().toString())
			.claim("rol", usuario.get().getRol().name())
			.issuedAt(ahora)
			.expiresAt(ahora.plus(jwt.duracion()))
			.build();
		JwsHeader cabecera = JwsHeader.with(MacAlgorithm.HS256).build();
		String token = jwtEncoder.encode(JwtEncoderParameters.from(cabecera, claims)).getTokenValue();
		return new Token(token, "Bearer", jwt.duracion().toSeconds());
	}

	static String normalizar(String email) {
		return email.strip().toLowerCase(Locale.ROOT);
	}

	record Token(String token, String tipo, long expiraEnSegundos) {
	}

}
