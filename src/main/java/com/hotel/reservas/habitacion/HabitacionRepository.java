package com.hotel.reservas.habitacion;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface HabitacionRepository extends JpaRepository<Habitacion, Long> {

	/** Bloquea la fila hasta que termine la transaccion; las demas solicitudes esperan aqui. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select h from Habitacion h where h.id = :id")
	Optional<Habitacion> buscarYBloquear(Long id);

	@Query("""
			select h from Habitacion h
			where h.capacidad >= :capacidad
			  and not exists (
			    select 1 from Reserva r
			    where r.habitacion = h
			      and (r.estado = CONFIRMADA or (r.estado = PENDIENTE and r.venceEn > :ahora))
			      and r.entrada < :salida
			      and r.salida > :entrada)
			order by h.numero
			""")
	List<Habitacion> buscarDisponibles(LocalDate entrada, LocalDate salida, int capacidad, Instant ahora);

}
