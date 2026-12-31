import { useCallback, useEffect, useState } from "react";
import type { ConSesion } from "./App";
import { api, ErrorApi, mensajeDe, RESERVAS_POR_PAGINA, type Reserva } from "./api";
import { contar, fechaLarga, hoy, noches, precio } from "./formato";
import type { Sesion } from "./sesion";

interface Props {
  sesion: Sesion | null;
  titulo: string;
  conSesion: ConSesion;
}

export function Reservas({ sesion, titulo, conSesion }: Props) {
  const [reservas, setReservas] = useState<Reserva[] | null>(null);
  const [siguiente, setSiguiente] = useState<number | null>(null);
  const [porCancelar, setPorCancelar] = useState<number | null>(null);
  const [error, setError] = useState("");
  const [ocupado, setOcupado] = useState(false);

  const alFallar = useCallback(
    (e: unknown) => {
      // Al entrar de nuevo cambia la sesión y la lista se vuelve a cargar sola.
      if (e instanceof ErrorApi && e.estado === 401) conSesion(() => {}, { caducada: true });
      else setError(mensajeDe(e));
    },
    [conSesion],
  );

  const cargar = useCallback(
    async (token: string, pagina: number, vigente: () => boolean = () => true) => {
      setError("");
      setOcupado(true);
      try {
        const nuevas = await api.reservas(token, pagina);
        if (!vigente()) return;
        setReservas((previas) => {
          const antes = pagina === 0 ? [] : (previas ?? []);
          return [...antes, ...nuevas.filter((n) => !antes.some((a) => a.id === n.id))];
        });
        setSiguiente(nuevas.length === RESERVAS_POR_PAGINA ? pagina + 1 : null);
      } catch (e) {
        if (vigente()) alFallar(e);
      } finally {
        if (vigente()) setOcupado(false);
      }
    },
    [alFallar],
  );

  useEffect(() => {
    if (!sesion) return;
    let vigente = true;
    void cargar(sesion.token, 0, () => vigente);
    return () => {
      vigente = false;
    };
  }, [sesion, cargar]);

  if (!sesion) {
    return (
      <>
        <h1>{titulo}</h1>
        <p>Entra en tu cuenta para ver y cancelar tus reservas.</p>
        <button onClick={() => conSesion(() => {})}>Entrar en mi cuenta</button>
      </>
    );
  }

  async function cancelar(token: string, id: number) {
    setError("");
    setOcupado(true);
    try {
      const cancelada = await api.cancelar(token, id);
      setReservas((previas) => previas?.map((r) => (r.id === id ? cancelada : r)) ?? null);
      setPorCancelar(null);
    } catch (e) {
      alFallar(e);
    } finally {
      setOcupado(false);
    }
  }

  return (
    <>
      <h1>{titulo}</h1>
      {error && (
        <p className="aviso error" role="alert">
          {error}{" "}
          {!reservas && (
            <button className="enlace" onClick={() => cargar(sesion.token, 0)}>
              Reintentar
            </button>
          )}
        </p>
      )}
      {!reservas && !error && <p className="secundario">Cargando reservas…</p>}
      {reservas?.length === 0 && (
        <p>
          Todavía no hay reservas. <a href="#">Busca una habitación</a>
        </p>
      )}
      <ul className="habitaciones" aria-busy={ocupado}>
        {reservas?.map((r) => {
          const cancelada = r.estado === "CANCELADA";
          return (
            <li key={r.id} className={cancelada ? "habitacion cancelada" : "habitacion"}>
              <span className="placa" aria-hidden="true">
                {r.habitacion}
              </span>
              <div className="descripcion">
                <h2>
                  <span className="oculto">Habitación {r.habitacion}, </span>
                  {fechaLarga(r.entrada)} a {fechaLarga(r.salida)}
                </h2>
                <p className="secundario">
                  {cancelada ? "Cancelada" : "Confirmada"} · Reserva n.º {r.id}
                </p>
              </div>
              <p className="importe">
                <strong>{precio(r.precioTotal)}</strong>
                <span className="secundario">{contar(noches(r.entrada, r.salida), "noche", "noches")}</span>
              </p>
              {!cancelada &&
                r.salida > hoy() &&
                (porCancelar === r.id ? (
                  <div className="acciones">
                    <button disabled={ocupado} onClick={() => cancelar(sesion.token, r.id)}>
                      Sí, cancelar
                    </button>
                    <button className="discreto" disabled={ocupado} onClick={() => setPorCancelar(null)}>
                      Mantener
                    </button>
                  </div>
                ) : (
                  <button
                    className="discreto"
                    aria-label={`Cancelar reserva ${r.id}`}
                    onClick={() => setPorCancelar(r.id)}
                  >
                    Cancelar
                  </button>
                ))}
            </li>
          );
        })}
      </ul>
      {siguiente !== null && (
        <button className="discreto" disabled={ocupado} onClick={() => cargar(sesion.token, siguiente)}>
          Ver más reservas
        </button>
      )}
    </>
  );
}
