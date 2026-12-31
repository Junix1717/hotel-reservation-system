import { useCallback, useEffect, useState } from "react";
import { Buscar } from "./Buscar";
import { Cuenta } from "./Cuenta";
import { Reservas } from "./Reservas";
import { guardarSesion, leerSesion, type Sesion } from "./sesion";

/** Pide una sesión y continúa con la acción que la necesitaba. */
export type ConSesion = (accion: (sesion: Sesion) => void, opciones?: { caducada?: boolean }) => void;

interface PeticionDeSesion {
  aviso?: string;
  continuar: (sesion: Sesion) => void;
}

export function App() {
  const [sesion, setSesion] = useState(leerSesion);
  const [peticion, setPeticion] = useState<PeticionDeSesion | null>(null);
  const [vista, setVista] = useState(location.hash);

  useEffect(() => {
    const alCambiar = () => setVista(location.hash);
    addEventListener("hashchange", alCambiar);
    return () => removeEventListener("hashchange", alCambiar);
  }, []);

  const cambiarSesion = useCallback((nueva: Sesion | null) => {
    guardarSesion(nueva);
    setSesion(nueva);
  }, []);

  const conSesion: ConSesion = useCallback(
    (accion, { caducada = false } = {}) => {
      if (caducada) cambiarSesion(null);
      else if (sesion) return accion(sesion);
      setPeticion({ continuar: accion, aviso: caducada ? "Tu sesión ha caducado. Entra de nuevo para continuar." : undefined });
    },
    [sesion, cambiarSesion],
  );

  const enReservas = vista === "#reservas";
  const tituloReservas = sesion?.admin ? "Todas las reservas" : "Mis reservas";

  return (
    <>
      <header className="cabecera">
        <a className="marca" href="#">
          <img src="/llave.svg" alt="" width="28" height="28" />
          Reservas de hotel
        </a>
        <nav aria-label="Principal">
          <a href="#" aria-current={enReservas ? undefined : "page"}>
            Buscar
          </a>
          <a href="#reservas" aria-current={enReservas ? "page" : undefined}>
            {tituloReservas}
          </a>
        </nav>
        <div className="usuario">
          {sesion ? (
            <>
              <span className="email" title={sesion.email}>
                {sesion.email}
              </span>
              <button className="discreto" onClick={() => cambiarSesion(null)}>
                Salir
              </button>
            </>
          ) : (
            <button className="discreto" onClick={() => conSesion(() => {})}>
              Entrar
            </button>
          )}
        </div>
      </header>

      <main>
        {enReservas ? (
          // La clave descarta la lista anterior al cambiar de cuenta.
          <Reservas key={sesion?.token ?? "sin-sesion"} sesion={sesion} titulo={tituloReservas} conSesion={conSesion} />
        ) : (
          <Buscar conSesion={conSesion} />
        )}
      </main>

      {peticion && (
        <Cuenta
          aviso={peticion.aviso}
          alCerrar={() => setPeticion(null)}
          alEntrar={(nueva) => {
            cambiarSesion(nueva);
            setPeticion(null);
            peticion.continuar(nueva);
          }}
        />
      )}
    </>
  );
}
