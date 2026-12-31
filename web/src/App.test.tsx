import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { expect, test, vi } from "vitest";
import { App } from "./App";
import { crearSesion, guardarSesion } from "./sesion";

const token = (rol = "CLIENTE") => `x.${btoa(JSON.stringify({ rol, exp: Date.now() / 1000 + 3600 }))}.x`;
const suite = { id: 5, numero: "301", tipo: "Suite", capacidad: 2, precioNoche: 180 };
const doble = { id: 2, numero: "102", tipo: "Doble", capacidad: 2, precioNoche: 70 };
const reserva = {
  id: 9,
  habitacionId: 5,
  habitacion: "301",
  entrada: "2090-07-01",
  salida: "2090-07-03",
  precioTotal: 360,
  estado: "CONFIRMADA",
  segundosParaPagar: null,
};
const pendiente = { ...reserva, estado: "PENDIENTE", segundosParaPagar: 300 };

type Respuesta = [estado: number, cuerpo: unknown];

/** Simula la API: cada ruta consume sus respuestas en orden y repite la última. */
function simularApi(rutas: Record<string, Respuesta[]>) {
  const fetchFalso = vi.fn(async (url: string, _opciones?: RequestInit) => {
    const cola = rutas[url.split("?")[0]!];
    if (!cola) throw new Error(`Ruta sin simular: ${url}`);
    const [estado, cuerpo] = cola.length > 1 ? cola.shift()! : cola[0]!;
    return new Response(JSON.stringify(cuerpo), { status: estado });
  });
  vi.stubGlobal("fetch", fetchFalso);
  return (ruta: string) => fetchFalso.mock.calls.filter(([url]) => url.split("?")[0] === ruta);
}

const boton = (name: string | RegExp) => screen.findByRole("button", { name });

test("quien no ha entrado crea una cuenta y la reserva continúa sola", async () => {
  const llamadas = simularApi({
    "/habitaciones/disponibles": [[200, [doble, suite]], [200, [doble]]],
    "/auth/registro": [[201, {}]],
    "/auth/login": [[200, { token: token() }]],
    "/reservas": [[201, pendiente]],
    "/reservas/9/pagar": [[200, reserva]],
  });
  render(<App />);
  await userEvent.click(await boton("Buscar"));
  await userEvent.click(await boton("Reservar habitación 301"));
  expect(llamadas("/reservas")).toHaveLength(0);

  await userEvent.click(await boton("Crear una cuenta nueva"));
  await userEvent.type(screen.getByLabelText("Nombre"), "Ana");
  await userEvent.type(screen.getByLabelText("Email"), "ana@hotel.test");
  await userEvent.type(screen.getByLabelText(/Contraseña/), "clave-de-prueba");
  await userEvent.click(await boton("Crear cuenta"));

  expect(await screen.findByRole("timer")).toBeTruthy();
  await userEvent.click(await boton(/^Pagar 360/));

  expect(await screen.findByText(/Pago aprobado. Habitación 301 reservada/)).toBeTruthy();
  expect(await screen.findByText("1 habitación libre")).toBeTruthy();
  const [, opciones] = llamadas("/reservas")[0]!;
  expect(JSON.parse(String(opciones?.body)).habitacionId).toBe(5);
  expect(opciones?.headers).toMatchObject({ Authorization: expect.stringContaining("Bearer x.") });
});

test("si alguien se adelanta, lo explica y muestra las que siguen libres", async () => {
  guardarSesion(crearSesion(token(), "luis@hotel.test"));
  simularApi({
    "/habitaciones/disponibles": [[200, [doble, suite]], [200, [doble]]],
    "/reservas": [[409, { detail: "La habitación ya está reservada en esas fechas" }]],
  });
  render(<App />);
  await userEvent.click(await boton("Buscar"));
  await userEvent.click(await boton("Reservar habitación 301"));

  expect(await screen.findByText(/Alguien acaba de reservar la habitación 301/)).toBeTruthy();
  await waitFor(() => expect(screen.queryByRole("button", { name: "Reservar habitación 301" })).toBeNull());
  expect(await boton("Reservar habitación 102")).toBeTruthy();
});

test("cancelar pide confirmación", async () => {
  guardarSesion(crearSesion(token(), "ana@hotel.test"));
  location.hash = "#reservas";
  const llamadas = simularApi({
    "/reservas": [[200, [reserva]]],
    "/reservas/9/cancelar": [[200, { ...reserva, estado: "CANCELADA" }]],
  });
  render(<App />);
  await userEvent.click(await boton("Cancelar reserva 9"));
  expect(llamadas("/reservas/9/cancelar")).toHaveLength(0);
  await userEvent.click(await boton("Sí, cancelar"));

  expect(await screen.findByText(/Cancelada/)).toBeTruthy();
  expect(screen.queryByRole("button", { name: "Cancelar reserva 9" })).toBeNull();
});

test("si la sesión caduca, vuelve a pedirla y carga las reservas", async () => {
  guardarSesion(crearSesion(token(), "ana@hotel.test"));
  location.hash = "#reservas";
  simularApi({
    "/reservas": [[401, null], [200, [reserva]]],
    "/auth/login": [[200, { token: token("ADMIN") }]],
  });
  render(<App />);
  expect(await screen.findByText(/Tu sesión ha caducado/)).toBeTruthy();
  await userEvent.type(screen.getByLabelText("Email"), "ana@hotel.test");
  await userEvent.type(screen.getByLabelText("Contraseña"), "clave-de-prueba");
  await userEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name: "Entrar" }));

  expect(await screen.findByText(/Reserva n.º 9/)).toBeTruthy();
  expect(screen.getByRole("heading", { name: "Todas las reservas" })).toBeTruthy();
});

test("un pago rechazado devuelve la habitación a la lista", async () => {
  guardarSesion(crearSesion(token(), "ana@hotel.test"));
  simularApi({
    "/habitaciones/disponibles": [[200, [suite]], [200, []], [200, [suite]]],
    "/reservas": [[201, pendiente]],
    "/reservas/9/pagar": [[402, { detail: "El pago se rechazó y la habitación queda libre" }]],
  });
  render(<App />);
  await userEvent.click(await boton("Buscar"));
  await userEvent.click(await boton("Reservar habitación 301"));
  await userEvent.click(await boton("Simular un pago rechazado"));

  expect(await screen.findByText(/El pago se rechazó/)).toBeTruthy();
  expect(await boton("Reservar habitación 301")).toBeTruthy();
});

test("cuando se agota el plazo ya no deja pagar", async () => {
  guardarSesion(crearSesion(token(), "ana@hotel.test"));
  location.hash = "#reservas";
  simularApi({ "/reservas": [[200, [{ ...pendiente, segundosParaPagar: 2 }]]] });
  render(<App />);
  await userEvent.click(await boton("Pagar reserva 9"));
  expect(await boton(/^Pagar 360/)).toBeTruthy();

  expect(await screen.findByText(/Se agotó el tiempo/, {}, { timeout: 4000 })).toBeTruthy();
  expect(screen.queryByRole("button", { name: /^Pagar 360/ })).toBeNull();
});
