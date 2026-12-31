package com.hotel.reservas.usuario;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "1. Cuentas")
@SecurityRequirements
@RestController
@RequestMapping("/auth")
class AuthController {

	private final AuthService auth;

	AuthController(AuthService auth) {
		this.auth = auth;
	}

	@Operation(summary = "Crea una cuenta de cliente")
	@ApiResponse(responseCode = "201", description = "Cuenta creada")
	@ApiResponse(responseCode = "400", description = "Datos no válidos",
			content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
	@ApiResponse(responseCode = "409", description = "El email ya está registrado",
			content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
	@PostMapping("/registro")
	@ResponseStatus(HttpStatus.CREATED)
	UsuarioRespuesta registrar(@Valid @RequestBody RegistroPeticion p) {
		Usuario u = auth.registrar(p.nombre(), p.email(), p.password());
		return new UsuarioRespuesta(u.getId(), u.getNombre(), u.getEmail(), u.getRol());
	}

	@Operation(summary = "Inicia sesión y devuelve un token")
	@ApiResponse(responseCode = "200", description = "Sesión iniciada")
	@ApiResponse(responseCode = "401", description = "Email o contraseña incorrectos",
			content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
	@PostMapping("/login")
	AuthService.Token login(@Valid @RequestBody LoginPeticion p) {
		return auth.login(p.email(), p.password());
	}

	record RegistroPeticion(@Schema(example = "Ana") @NotBlank @Size(max = 100) String nombre,
			@Schema(example = "ana@example.com") @NotBlank @Email @Size(max = 254) String email,
			@Schema(example = "una-clave-larga") @NotNull @Size(min = 8, max = 72) String password) {
	}

	record LoginPeticion(@Schema(example = "ana@example.com") @NotBlank String email,
			@Schema(example = "una-clave-larga") @NotBlank String password) {
	}

	record UsuarioRespuesta(Long id, String nombre, String email, Rol rol) {
	}

}
