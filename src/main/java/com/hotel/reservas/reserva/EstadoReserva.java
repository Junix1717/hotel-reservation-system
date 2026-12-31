package com.hotel.reservas.reserva;

public enum EstadoReserva {

	/** Retiene la habitacion mientras se paga. */
	PENDIENTE,
	/** Pagada. */
	CONFIRMADA,
	/** Anulada por la persona; si estaba pagada, se reembolsa. */
	CANCELADA,
	/** Se agoto el plazo para pagar. */
	VENCIDA,
	/** El pago se rechazo. */
	RECHAZADA

}
