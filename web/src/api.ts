export interface Habitacion {
  id: number;
  numero: string;
  tipo: string;
  capacidad: number;
  precioNoche: number;
}

export interface Reserva {
  id: number;
  habitacionId: number;
  habitacion: string;
  entrada: string;
  salida: string;
  precioTotal: number;
  estado: "PENDIENTE" | "CONFIRMADA" | "CANCELADA" | "VENCIDA" | "RECHAZADA";
  /** Momento, según este dispositivo, en que se agota el plazo. Solo si está pendiente de pago. */
  limite?: number;
}

type ReservaRecibida = Reserva & { segundosParaPagar: number | null };

/** La API envía los segundos que quedan, así no importa que el reloj del dispositivo vaya mal. */
function conLimite({ segundosParaPagar, ...reserva }: ReservaRecibida): Reserva {
  return segundosParaPagar == null ? reserva : { ...reserva, limite: Date.now() + segundosParaPagar * 1000 };
}

export interface Fechas {
  entrada: string;
  salida: string;
}

export const RESERVAS_POR_PAGINA = 20;

export class ErrorApi extends Error {
  constructor(
    readonly estado: number,
    mensaje: string,
  ) {
    super(mensaje);
  }
}

/** Texto para mostrar a la persona, sea cual sea el fallo. */
export function mensajeDe(error: unknown): string {
  return error instanceof ErrorApi ? error.message : "Algo ha fallado. Inténtalo de nuevo.";
}

async function pedir<T>(ruta: string, opciones: { token?: string; cuerpo?: unknown } = {}): Promise<T> {
  const cabeceras: Record<string, string> = {};
  if (opciones.token) cabeceras.Authorization = `Bearer ${opciones.token}`;
  if (opciones.cuerpo !== undefined) cabeceras["Content-Type"] = "application/json";

  let respuesta: Response;
  try {
    respuesta = await fetch(ruta, {
      method: opciones.cuerpo === undefined ? "GET" : "POST",
      headers: cabeceras,
      body: opciones.cuerpo === undefined ? undefined : JSON.stringify(opciones.cuerpo),
    });
  } catch {
    throw new ErrorApi(0, "No hay conexión con el hotel. Comprueba tu red e inténtalo de nuevo.");
  }

  const datos = await respuesta.json().catch(() => null);
  if (!respuesta.ok) throw new ErrorApi(respuesta.status, detalle(respuesta.status, datos));
  return datos as T;
}

function detalle(estado: number, datos: { detail?: string; errores?: Record<string, string> } | null): string {
  if (estado >= 500) return "El servicio no responde ahora mismo. Inténtalo en unos minutos.";
  const campos = Object.entries(datos?.errores ?? {}).map(([campo, error]) => `${campo}: ${error}`);
  if (campos.length > 0) return campos.join(". ");
  return datos?.detail ?? "No se pudo completar la solicitud.";
}

export const api = {
  registrar: (nombre: string, email: string, password: string) =>
    pedir<unknown>("/auth/registro", { cuerpo: { nombre, email, password } }),

  entrar: (email: string, password: string) =>
    pedir<{ token: string }>("/auth/login", { cuerpo: { email, password } }),

  disponibles: ({ entrada, salida }: Fechas, capacidad: number) =>
    pedir<Habitacion[]>(
      `/habitaciones/disponibles?${new URLSearchParams({ entrada, salida, capacidad: String(capacidad) })}`,
    ),

  reservar: (token: string, habitacionId: number, { entrada, salida }: Fechas) =>
    pedir<ReservaRecibida>("/reservas", { token, cuerpo: { habitacionId, entrada, salida } }).then(conLimite),

  reservas: (token: string, pagina: number) =>
    pedir<ReservaRecibida[]>(`/reservas?page=${pagina}&size=${RESERVAS_POR_PAGINA}`, { token }).then((r) =>
      r.map(conLimite),
    ),

  /** Pago simulado: quien prueba la demo elige el resultado. */
  pagar: (token: string, id: number, resultado: "APROBADO" | "RECHAZADO") =>
    pedir<ReservaRecibida>(`/reservas/${id}/pagar`, { token, cuerpo: { resultado } }).then(conLimite),

  cancelar: (token: string, id: number) =>
    pedir<ReservaRecibida>(`/reservas/${id}/cancelar`, { token, cuerpo: {} }).then(conLimite),
};
