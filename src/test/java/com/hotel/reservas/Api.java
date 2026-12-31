package com.hotel.reservas;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Cliente HTTP minimo: las pruebas entran por la red, como lo haria un usuario. */
record Api(int puerto) {

	private static final HttpClient HTTP = HttpClient.newHttpClient();

	private static final JsonMapper JSON = JsonMapper.builder().build();

	record Respuesta(int estado, JsonNode cuerpo) {
	}

	Respuesta get(String ruta, String token) {
		return enviar(peticion(ruta, token).GET());
	}

	Respuesta post(String ruta, String token, Object cuerpo) {
		return enviar(peticion(ruta, token).header("Content-Type", "application/json")
			.POST(BodyPublishers.ofString(JSON.writeValueAsString(cuerpo))));
	}

	Respuesta reservar(String token, long habitacion, LocalDate entrada, LocalDate salida) {
		return post("/reservas", token,
				Map.of("habitacionId", habitacion, "entrada", entrada.toString(), "salida", salida.toString()));
	}

	Respuesta pagar(String token, long reserva, String resultado) {
		return post("/reservas/" + reserva + "/pagar", token, Map.of("resultado", resultado));
	}

	/** Registra un cliente nuevo y devuelve su token. */
	String cliente(String nombre) {
		String email = nombre + "-" + UUID.randomUUID() + "@hotel.test";
		post("/auth/registro", null, Map.of("nombre", nombre, "email", email, "password", "clave-de-prueba"));
		return login(email, "clave-de-prueba");
	}

	String admin() {
		return login("admin@hotel.test", "admin-de-prueba");
	}

	/** Cada prueba usa su propia habitacion, asi no se estorban entre si. */
	long habitacionNueva() {
		Respuesta r = post("/habitaciones", admin(), Map.of("numero", UUID.randomUUID().toString().substring(0, 8),
				"tipo", "Doble", "capacidad", 2, "precioNoche", 80));
		return r.cuerpo().get("id").asLong();
	}

	private String login(String email, String password) {
		return post("/auth/login", null, Map.of("email", email, "password", password)).cuerpo()
			.get("token")
			.asString();
	}

	private HttpRequest.Builder peticion(String ruta, String token) {
		HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + puerto + ruta));
		return token == null ? b : b.header("Authorization", "Bearer " + token);
	}

	private static Respuesta enviar(HttpRequest.Builder b) {
		try {
			var r = HTTP.send(b.build(), BodyHandlers.ofString());
			return new Respuesta(r.statusCode(), r.body().isEmpty() ? null : JSON.readTree(r.body()));
		}
		catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}

}
