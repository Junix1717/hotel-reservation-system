package com.hotel.reservas.reserva;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface ReservaRepository extends JpaRepository<Reserva, Long> {

	/** Libera las fechas que retenia quien no pago a tiempo. Si justo esta pagando, espera a que termine. */
	@Modifying
	@Query("""
			update Reserva r set r.estado = VENCIDA
			where r.habitacion.id = :habitacionId
			  and r.estado = PENDIENTE
			  and r.venceEn <= :ahora
			  and r.entrada < :salida
			  and r.salida > :entrada
			""")
	int vencerCruces(Long habitacionId, LocalDate entrada, LocalDate salida, Instant ahora);

	/** Dos estancias se cruzan si cada una empieza antes de que termine la otra. */
	@Query("""
			select count(r) > 0 from Reserva r
			where r.habitacion.id = :habitacionId
			  and r.estado in (PENDIENTE, CONFIRMADA)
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

	/** Pagar, cancelar y vencer compiten por esta fila: solo una operacion la cambia a la vez. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select r from Reserva r where r.id = :id")
	Optional<Reserva> buscarYBloquear(Long id);

}
