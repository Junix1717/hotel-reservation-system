package com.hotel.reservas;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.hotel.reservas.reserva.LimpiezaDeVencidas;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class ReservasApiTest {

	private static final LocalDate LUNES = LocalDate.now().plusDays(30);

	@LocalServerPort
	int puerto;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	MeterRegistry metricas;

	@Autowired
	LimpiezaDeVencidas limpieza;

	Api api;

	@DynamicPropertySource
	static void baseDeDatos(DynamicPropertyRegistry r) {
		r.add("spring.datasource.url", Postgres.CONTENEDOR::getJdbcUrl);
		r.add("spring.datasource.username", Postgres.CONTENEDOR::getUsername);
		r.add("spring.datasource.password", Postgres.CONTENEDOR::getPassword);
	}

	@BeforeEach
	void preparar() {
		api = new Api(puerto);
	}

	// --- Reservas

	@Test
	void flujoCompletoDeUnCliente() {
		String ana = api.cliente("ana");
		long habitacion = api.habitacionNueva();
		assertThat(disponible(habitacion, LUNES, LUNES.plusDays(3))).isTrue();

		var creada = api.reservar(ana, habitacion, LUNES, LUNES.plusDays(3));
		assertThat(creada.estado()).isEqualTo(201);
		assertThat(creada.cuerpo().get("precioTotal").asDouble()).isEqualTo(240.0);
		assertThat(disponible(habitacion, LUNES, LUNES.plusDays(3))).isFalse();

		String ruta = "/reservas/" + creada.cuerpo().get("id").asLong();
		assertThat(creada.cuerpo().get("estado").asString()).isEqualTo("PENDIENTE");
		assertThat(creada.cuerpo().get("segundosParaPagar").asLong()).isBetween(1L, 300L);
		assertThat(api.pagar(ana, creada.cuerpo().get("id").asLong(), "APROBADO").estado()).isEqualTo(200);
		assertThat(api.get(ruta, ana).cuerpo().get("estado").asString()).isEqualTo("CONFIRMADA");
		assertThat(api.post(ruta + "/cancelar", ana, Map.of()).cuerpo().get("estado").asString())
			.isEqualTo("CANCELADA");

		assertThat(disponible(habitacion, LUNES, LUNES.plusDays(3))).isTrue();
		assertThat(api.reservar(ana, habitacion, LUNES, LUNES.plusDays(3)).estado()).isEqualTo(201);
	}

	@Test
	void soloChocanLasEstanciasQueSeCruzan() {
		String ana = api.cliente("ana");
		long habitacion = api.habitacionNueva();
		assertThat(api.reservar(ana, habitacion, LUNES, LUNES.plusDays(3)).estado()).isEqualTo(201);

		// Dentro, solapada al final y envolviendo a la existente.
		assertThat(api.reservar(ana, habitacion, LUNES.plusDays(1), LUNES.plusDays(2)).estado()).isEqualTo(409);
		assertThat(api.reservar(ana, habitacion, LUNES.plusDays(2), LUNES.plusDays(5)).estado()).isEqualTo(409);
		assertThat(api.reservar(ana, habitacion, LUNES.minusDays(1), LUNES.plusDays(4)).estado()).isEqualTo(409);
		// El dia de salida se puede volver a ocupar.
		assertThat(api.reservar(ana, habitacion, LUNES.plusDays(3), LUNES.plusDays(4)).estado()).isEqualTo(201);
		assertThat(api.reservar(ana, habitacion, LUNES.minusDays(2), LUNES).estado()).isEqualTo(201);
	}

	@Test
	void rechazaPeticionesInvalidas() {
		String ana = api.cliente("ana");
		long habitacion = api.habitacionNueva();
		assertThat(api.reservar(ana, habitacion, LUNES, LUNES).estado()).isEqualTo(400);
		var pasada = api.reservar(ana, habitacion, LocalDate.now().minusDays(5), LUNES);
		assertThat(pasada.estado()).isEqualTo(400);
		assertThat(pasada.cuerpo().get("errores").has("entrada")).isTrue();
		assertThat(api.reservar(ana, 999_999, LUNES, LUNES.plusDays(1)).estado()).isEqualTo(404);
		assertThat(api.get("/habitaciones/disponibles?entrada=ayer&salida=hoy", null).estado()).isEqualTo(400);
		assertThat(api.get("/habitaciones/disponibles?entrada=2030-01-02&salida=2030-01-01", null).estado())
			.isEqualTo(400);
	}

	// --- Concurrencia

	@Test
	void cincuentaSolicitudesSimultaneasDanUnaReserva() throws Exception {
		long habitacion = api.habitacionNueva();
		String[] tokens = { api.cliente("ana"), api.cliente("luis"), api.cliente("sofia") };
		double frenadasPorRestriccion = rechazadas("restriccion");

		Map<Integer, Integer> codigos = Rafaga.lanzar(50,
				i -> api.reservar(tokens[i % 3], habitacion, LUNES, LUNES.plusDays(2)));

		assertThat(codigos).isEqualTo(Map.of(201, 1, 409, 49));
		assertThat(activas(habitacion)).isEqualTo(1);
		// Los 49 rechazos salieron del bloqueo: la segunda defensa no tuvo que actuar.
		assertThat(rechazadas("restriccion")).isEqualTo(frenadasPorRestriccion);
	}

	@Test
	void laRestriccionProtegeAunqueAlguienSeSalteElBloqueo() {
		long habitacion = api.habitacionNueva();
		assertThat(api.reservar(api.cliente("ana"), habitacion, LUNES, LUNES.plusDays(3)).estado()).isEqualTo(201);

		assertThatThrownBy(() -> jdbc.sql("""
				INSERT INTO reserva (habitacion_id, usuario_id, entrada, salida, precio_total, estado, creada_en)
				SELECT habitacion_id, usuario_id, entrada + 1, salida + 1, precio_total, 'CONFIRMADA', now()
				FROM reserva WHERE habitacion_id = ?
				""").param(habitacion).update()).isInstanceOf(DataIntegrityViolationException.class)
			.hasMessageContaining("reserva_sin_cruces");
	}

	// --- Pagos

	@Test
	void unPagoRechazadoLiberaLaHabitacion() {
		String ana = api.cliente("ana");
		long habitacion = api.habitacionNueva();
		long id = retener(ana, habitacion);

		assertThat(api.pagar(ana, id, "RECHAZADO").estado()).isEqualTo(402);

		assertThat(estado(ana, id)).isEqualTo("RECHAZADA");
		assertThat(pagos(id)).containsExactly("RECHAZADO");
		assertThat(disponible(habitacion, LUNES, LUNES.plusDays(2))).isTrue();
		assertThat(api.pagar(ana, id, "APROBADO").estado()).isEqualTo(409);
	}

	@Test
	void unaRetencionCaducadaLiberaLaHabitacionSinEsperarALaLimpieza() {
		String ana = api.cliente("ana");
		String luis = api.cliente("luis");
		long habitacion = api.habitacionNueva();
		long id = retener(ana, habitacion);
		assertThat(api.reservar(luis, habitacion, LUNES, LUNES.plusDays(2)).estado()).isEqualTo(409);

		agotarPlazo(id);

		assertThat(disponible(habitacion, LUNES, LUNES.plusDays(2))).isTrue();
		assertThat(api.pagar(ana, id, "APROBADO").estado()).isEqualTo(409);
		assertThat(api.reservar(luis, habitacion, LUNES, LUNES.plusDays(2)).estado()).isEqualTo(201);
		assertThat(estado(ana, id)).isEqualTo("VENCIDA");
		assertThat(pagos(id)).isEmpty();
	}

	@Test
	void laLimpiezaSoloVenceLasPendientesCaducadas() {
		String ana = api.cliente("ana");
		long caducada = retener(ana, api.habitacionNueva());
		long vigente = retener(ana, api.habitacionNueva());
		long pagada = retener(ana, api.habitacionNueva());
		api.pagar(ana, pagada, "APROBADO");
		agotarPlazo(caducada);
		agotarPlazo(pagada);

		limpieza.limpiar();

		assertThat(estado(ana, caducada)).isEqualTo("VENCIDA");
		assertThat(estado(ana, vigente)).isEqualTo("PENDIENTE");
		assertThat(estado(ana, pagada)).isEqualTo("CONFIRMADA");
	}

	@Test
	void cincuentaPagosSimultaneosCobranUnaVez() throws Exception {
		String ana = api.cliente("ana");
		long id = retener(ana, api.habitacionNueva());

		Set<String> motivos = ConcurrentHashMap.newKeySet();
		Map<Integer, Integer> codigos = Rafaga.lanzar(50, i -> {
			var r = api.pagar(ana, id, "APROBADO");
			if (r.estado() != 200) {
				motivos.add(r.cuerpo().get("detail").asString());
			}
			return r;
		});

		assertThat(codigos).isEqualTo(Map.of(200, 1, 409, 49));
		// Este mensaje sale del bloqueo; si lo frenara el indice unico, seria otro.
		assertThat(motivos).containsExactly("La reserva ya está pagada");
		assertThat(pagos(id)).containsExactly("APROBADO");
	}

	@Test
	void cancelarUnaReservaPagadaLaReembolsa() {
		String ana = api.cliente("ana");
		long id = retener(ana, api.habitacionNueva());
		api.pagar(ana, id, "APROBADO");

		assertThat(api.post("/reservas/" + id + "/cancelar", ana, Map.of()).estado()).isEqualTo(200);

		assertThat(pagos(id)).containsExactly("REEMBOLSADO");
		assertThat(api.pagar(ana, id, "APROBADO").estado()).isEqualTo(409);
	}

	// --- Seguridad

	@Test
	void cadaClienteVeSoloSusReservas() {
		String ana = api.cliente("ana");
		String luis = api.cliente("luis");
		long id = api.reservar(ana, api.habitacionNueva(), LUNES, LUNES.plusDays(1)).cuerpo().get("id").asLong();

		assertThat(api.get("/reservas", ana).cuerpo()).hasSize(1);
		assertThat(api.get("/reservas", luis).cuerpo()).isEmpty();
		assertThat(api.get("/reservas/" + id, luis).estado()).isEqualTo(404);
		assertThat(api.post("/reservas/" + id + "/cancelar", luis, Map.of()).estado()).isEqualTo(404);
		assertThat(api.pagar(luis, id, "APROBADO").estado()).isEqualTo(404);
		assertThat(api.get("/reservas/" + id, ana).cuerpo().get("estado").asString()).isEqualTo("PENDIENTE");
		assertThat(api.get("/reservas/" + id, api.admin()).estado()).isEqualTo(200);
	}

	@Test
	void exigeTokenValidoYRol() {
		String ana = api.cliente("ana");
		var habitacion = Map.of("numero", "X1", "tipo", "Doble", "capacidad", 2, "precioNoche", 80);
		assertThat(api.get("/reservas", null).estado()).isEqualTo(401);
		assertThat(api.get("/reservas", ana + "x").estado()).isEqualTo(401);
		assertThat(api.post("/habitaciones", null, habitacion).estado()).isEqualTo(401);
		assertThat(api.post("/habitaciones", ana, habitacion).estado()).isEqualTo(403);
	}

	@Test
	void registroYLogin() {
		String email = "Ana." + UUID.randomUUID() + "@Hotel.test";
		var alta = Map.of("nombre", "Ana", "email", email, "password", "clave-de-prueba", "rol", "ADMIN");
		var creada = api.post("/auth/registro", null, alta);
		assertThat(creada.estado()).isEqualTo(201);
		// Nadie puede darse de alta como ADMIN.
		assertThat(creada.cuerpo().get("rol").asString()).isEqualTo("CLIENTE");
		assertThat(creada.cuerpo().has("password")).isFalse();
		assertThat(api.post("/auth/registro", null, alta).estado()).isEqualTo(409);
		assertThat(api.post("/auth/login", null, Map.of("email", email, "password", "incorrecta")).estado())
			.isEqualTo(401);
		assertThat(api.post("/auth/login", null, Map.of("email", "nadie@hotel.test", "password", "x")).estado())
			.isEqualTo(401);
	}

	// --- Documentacion

	@Test
	void laDocumentacionEsPublicaEIndicaQueExigeToken() throws Exception {
		var docs = api.get("/v3/api-docs", null);
		assertThat(docs.estado()).isEqualTo(200);
		var rutas = docs.cuerpo().get("paths");
		assertThat(rutas.propertyNames()).containsExactlyInAnyOrder("/auth/registro", "/auth/login",
				"/habitaciones/disponibles", "/habitaciones", "/reservas", "/reservas/{id}",
				"/reservas/{id}/cancelar", "/reservas/{id}/pagar");
		// Una lista vacia anula el requisito global de token.
		assertThat(docs.cuerpo().get("security").get(0).has("token")).isTrue();
		assertThat(rutas.get("/auth/login").get("post").get("security")).isEmpty();
		assertThat(rutas.get("/reservas").get("post").has("security")).isFalse();
		assertThat(rutas.get("/reservas").get("post").get("responses").propertyNames())
			.containsExactlyInAnyOrder("201", "400", "401", "404", "409");

		var pagina = HttpClient.newHttpClient()
			.send(HttpRequest.newBuilder(URI.create("http://localhost:" + puerto + "/swagger-ui/index.html")).build(),
					BodyHandlers.discarding());
		assertThat(pagina.statusCode()).isEqualTo(200);
	}

	private long retener(String token, long habitacion) {
		return api.reservar(token, habitacion, LUNES, LUNES.plusDays(2)).cuerpo().get("id").asLong();
	}

	private void agotarPlazo(long reserva) {
		jdbc.sql("UPDATE reserva SET vence_en = clock_timestamp() WHERE id = ?").param(reserva).update();
	}

	private String estado(String token, long reserva) {
		return api.get("/reservas/" + reserva, token).cuerpo().get("estado").asString();
	}

	private List<String> pagos(long reserva) {
		return jdbc.sql("SELECT estado FROM pago WHERE reserva_id = ?").param(reserva).query(String.class).list();
	}

	private boolean disponible(long habitacion, LocalDate entrada, LocalDate salida) {
		return api.get("/habitaciones/disponibles?entrada=" + entrada + "&salida=" + salida, null)
			.cuerpo()
			.valueStream()
			.anyMatch(h -> h.get("id").asLong() == habitacion);
	}

	private long activas(long habitacion) {
		return jdbc.sql("SELECT count(*) FROM reserva WHERE habitacion_id = ? AND estado IN ('PENDIENTE', 'CONFIRMADA')")
			.param(habitacion)
			.query(Long.class)
			.single();
	}

	private double rechazadas(String motivo) {
		return metricas.get("reservas.rechazadas").tag("motivo", motivo).counter().count();
	}

}
