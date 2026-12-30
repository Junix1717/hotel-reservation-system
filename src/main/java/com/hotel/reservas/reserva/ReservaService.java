package com.hotel.reservas.reserva;

import java.time.LocalDate;
import java.util.List;

import com.hotel.reservas.error.NegocioException;
import com.hotel.reservas.habitacion.Habitacion;
import com.hotel.reservas.habitacion.HabitacionRepository;
import com.hotel.reservas.usuario.UsuarioRepository;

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

	ReservaService(ReservaRepository reservas, HabitacionRepository habitaciones, UsuarioRepository usuarios) {
		this.reservas = reservas;
		this.habitaciones = habitaciones;
		this.usuarios = usuarios;
	}

	/**
	 * Se bloquea la habitacion y no la reserva, porque la reserva aun no existe. El bloqueo vive en
	 * PostgreSQL, asi que funciona igual con una instancia que con varias.
	 */
	@Transactional
	public Reserva crear(Long usuarioId, Long habitacionId, LocalDate entrada, LocalDate salida) {
		Habitacion habitacion = habitaciones.buscarYBloquear(habitacionId)
			.orElseThrow(() -> new NegocioException(HttpStatus.NOT_FOUND, "La habitación no existe"));
		// Esta consulta debe ir despues del bloqueo: en READ COMMITTED ve lo que confirmo quien lo tenia antes.
		if (reservas.existeCruce(habitacionId, entrada, salida)) {
			throw new HabitacionOcupadaException();
		}
		return reservas.saveAndFlush(new Reserva(habitacion, usuarios.getReferenceById(usuarioId), entrada, salida));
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
			.filter(r -> solicitante.admin() || r.getUsuario().getId().equals(solicitante.id()))
			.orElseThrow(() -> new NegocioException(HttpStatus.NOT_FOUND, "La reserva no existe"));
	}

	/** Idempotente: cancelar dos veces deja el mismo resultado. */
	@Transactional
	public Reserva cancelar(Solicitante solicitante, Long id) {
		Reserva reserva = consultar(solicitante, id);
		reserva.cancelar();
		return reserva;
	}

	record Solicitante(Long id, boolean admin) {
	}

}
