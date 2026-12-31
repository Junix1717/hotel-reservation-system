const DIA = 86_400_000;
// La API guarda importes sin moneda; se elige aquí, en un solo sitio.
const dinero = new Intl.NumberFormat("es", { style: "currency", currency: "EUR" });
const fecha = new Intl.DateTimeFormat("es", { weekday: "short", day: "numeric", month: "short", year: "numeric", timeZone: "UTC" });

export const precio = (importe: number) => dinero.format(importe);

/** Las fechas viajan como AAAA-MM-DD; se tratan en UTC para que no cambien de día. */
export const fechaLarga = (iso: string) => fecha.format(new Date(iso));

export const noches = (entrada: string, salida: string) => Math.round((Date.parse(salida) - Date.parse(entrada)) / DIA);

export const sumarDias = (iso: string, dias: number) => new Date(Date.parse(iso) + dias * DIA).toISOString().slice(0, 10);

/** Hoy según el reloj de la persona, no en UTC. */
export function hoy(): string {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
}

export const contar = (n: number, uno: string, varios: string) => `${n} ${n === 1 ? uno : varios}`;
