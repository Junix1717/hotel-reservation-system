package com.hotel.reservas.reserva;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface ReservaRepository extends JpaRepository<Reserva, Long> {

	/** Dos estancias se cruzan si cada una empieza antes de que termine la otra. */
	@Query("""
			select count(r) > 0 from Reserva r
			where r.habitacion.id = :habitacionId
			  and r.estado <> com.hotel.reservas.reserva.EstadoReserva.CANCELADA
			  and r.entrada < :salida
			  and r.salida > :entrada
			""")
	boolean existeCruce(Long habitacionId, LocalDate entrada, LocalDate salida);

	@EntityGraph(attributePaths = "habitacion")
	@Query("select r from Reserva r order by r.id desc")
	List<Reserva> listarTodas(Pageable pagina);

	@EntityGraph(attributePaths = "habitacion")
	@Query("select r from Reserva r where r.usuario.id = :usuarioId order by r.id desc")
	List<Reserva> listarDe(Long usuarioId, Pageable pagina);

	@EntityGraph(attributePaths = "habitacion")
	@Query("select r from Reserva r where r.id = :id")
	Optional<Reserva> buscarConHabitacion(Long id);

}
