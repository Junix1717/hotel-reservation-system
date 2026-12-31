package com.hotel.reservas.reserva;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.hotel.reservas.Reloj;
import com.hotel.reservas.error.NegocioException;
import com.hotel.reservas.habitacion.Habitacion;
import com.hotel.reservas.habitacion.HabitacionRepository;
import com.hotel.reservas.usuario.UsuarioRepository;
import org.hibernate.Hibernate;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class ReservaService {

	private final ReservaRepository reservas;

	private final HabitacionRepository habitaciones;

	private final UsuarioRepository usuarios;

	private final PagoRepository pagos;

	private final Reloj reloj;

	private final Duration plazo;

	ReservaService(ReservaRepository reservas, HabitacionRepository habitaciones, UsuarioRepository usuarios,
			PagoRepository pagos, Reloj reloj, @Value("${app.pagos.plazo}") Duration plazo) {
		this.reservas = reservas;
		this.habitaciones = habitaciones;
		this.usuarios = usuarios;
		this.pagos = pagos;
		this.reloj = reloj;
		this.plazo = plazo;
	}

	/**
	 * Se bloquea la habitacion y no la reserva, porque la reserva aun no existe. El bloqueo vive en
	 * PostgreSQL, asi que funciona igual con una instancia que con varias.
	 */
	@Transactional
	public Reserva crear(Long usuarioId, Long habitacionId, LocalDate entrada, LocalDate salida) {
		Habitacion habitacion = habitaciones.buscarYBloquear(habitacionId)
			.orElseThrow(() -> new NegocioException(HttpStatus.NOT_FOUND, "La habitación no existe"));
		Instant ahora = reloj.ahora();
		reservas.vencerCruces(habitacionId, entrada, salida, ahora);
		// Esta consulta debe ir despues del bloqueo: en READ COMMITTED ve lo que confirmo quien lo tenia antes.
		if (reservas.existeCruce(habitacionId, entrada, salida)) {
			throw new HabitacionOcupadaException();
		}
		return reservas.saveAndFlush(
				new Reserva(habitacion, usuarios.getReferenceById(usuarioId), entrada, salida, ahora, plazo));
	}

	@Transactional(readOnly = true)
	public List<Reserva> listar(Solicitante solicitante, Pageable pagina) {
		Pageable sinOrden = PageRequest.of(pagina.getPageNumber(), pagina.getPageSize());
		return solicitante.admin() ? reservas.listarTodas(sinOrden) : reservas.listarDe(solicitante.id(), sinOrden);
	}

	/** Una reserva ajena responde igual que una inexistente, para no revelar que existe. */
	@Transactional(readOnly = true)
	public Reserva consultar(Solicitante solicitante, Long id) {
		return reservas.buscarConHabitacion(id)
			.filter(r -> puedeVer(solicitante, r))
			.orElseThrow(ReservaService::noExiste);
	}

	/**
	 * El plazo se comprueba con la fila bloqueada: o se paga a tiempo, o la reserva vence, nunca ambas cosas.
	 * El cobro simulado es inmediato y cabe en la transaccion; una pasarela real tendria que ir fuera.
	 */
	@Transactional
	public Reserva pagar(Solicitante solicitante, Long id, boolean aprobado) {
		Reserva reserva = bloquear(solicitante, id);
		Instant ahora = reloj.ahora();
		switch (reserva.getEstado()) {
			case CONFIRMADA -> throw new NegocioException(HttpStatus.CONFLICT, "La reserva ya está pagada");
			case CANCELADA, RECHAZADA ->
				throw new NegocioException(HttpStatus.CONFLICT, "La reserva ya no está activa");
			case VENCIDA -> throw plazoAgotado();
			case PENDIENTE -> {
				if (!reserva.getVenceEn().isAfter(ahora)) {
					throw plazoAgotado();
				}
			}
		}
		pagos.save(new Pago(reserva, aprobado ? Pago.Estado.APROBADO : Pago.Estado.RECHAZADO, ahora));
		reserva.pasarA(aprobado ? EstadoReserva.CONFIRMADA : EstadoReserva.RECHAZADA);
		return reserva;
	}

	/** Idempotente: si la reserva ya no ocupa la habitacion, se devuelve tal como esta. */
	@Transactional
	public Reserva cancelar(Solicitante solicitante, Long id) {
		Reserva reserva = bloquear(solicitante, id);
		if (reserva.getEstado() == EstadoReserva.CONFIRMADA || reserva.getEstado() == EstadoReserva.PENDIENTE) {
			pagos.reembolsar(id);
			reserva.pasarA(EstadoReserva.CANCELADA);
		}
		return reserva;
	}

	private Reserva bloquear(Solicitante solicitante, Long id) {
		Reserva reserva = reservas.buscarYBloquear(id)
			.filter(r -> puedeVer(solicitante, r))
			.orElseThrow(ReservaService::noExiste);
		// Se carga aparte para no bloquear tambien la habitacion.
		Hibernate.initialize(reserva.getHabitacion());
		return reserva;
	}

	private static boolean puedeVer(Solicitante solicitante, Reserva r) {
		return solicitante.admin() || r.getUsuario().getId().equals(solicitante.id());
	}

	private static NegocioException noExiste() {
		return new NegocioException(HttpStatus.NOT_FOUND, "La reserva no existe");
	}

	private static NegocioException plazoAgotado() {
		return new NegocioException(HttpStatus.CONFLICT, "Se agotó el tiempo para pagar esta reserva");
	}

	record Solicitante(Long id, boolean admin) {
	}

}
