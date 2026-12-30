package com.hotel.reservas.usuario;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
class AuthController {

	private final AuthService auth;

	AuthController(AuthService auth) {
		this.auth = auth;
	}

	@PostMapping("/registro")
	@ResponseStatus(HttpStatus.CREATED)
	UsuarioRespuesta registrar(@Valid @RequestBody RegistroPeticion p) {
		Usuario u = auth.registrar(p.nombre(), p.email(), p.password());
		return new UsuarioRespuesta(u.getId(), u.getNombre(), u.getEmail(), u.getRol());
	}

	@PostMapping("/login")
	AuthService.Token login(@Valid @RequestBody LoginPeticion p) {
		return auth.login(p.email(), p.password());
	}

	record RegistroPeticion(@NotBlank @Size(max = 100) String nombre, @NotBlank @Email @Size(max = 254) String email,
			@NotNull @Size(min = 8, max = 72) String password) {
	}

	record LoginPeticion(@NotBlank String email, @NotBlank String password) {
	}

	record UsuarioRespuesta(Long id, String nombre, String email, Rol rol) {
	}

}
