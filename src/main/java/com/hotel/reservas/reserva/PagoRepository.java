package com.hotel.reservas.reserva;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface PagoRepository extends JpaRepository<Pago, Long> {

	@Modifying
	@Query("update Pago p set p.estado = REEMBOLSADO where p.reserva.id = :reservaId and p.estado = APROBADO")
	int reembolsar(Long reservaId);

}
