import { useEffect, useRef, useState } from "react";
import { api, ErrorApi, mensajeDe, type Reserva } from "./api";
import { minutos, useCuentaAtras } from "./CuentaAtras";
import { fechaLarga, precio } from "./formato";
import type { Sesion } from "./sesion";

export interface Aviso {
  tipo: "exito" | "error";
  texto: string;
}

interface Props {
  sesion: Sesion;
  reserva: Reserva;
  /** El pago se resolvió, bien o mal: la reserva ya no está pendiente. */
  alTerminar: (aviso: Aviso) => void;
  alCaducarSesion: () => void;
  alCerrar: () => void;
}

export function Pago({ sesion, reserva, alTerminar, alCaducarSesion, alCerrar }: Props) {
  const dialogo = useRef<HTMLDialogElement>(null);
  const [error, setError] = useState("");
  const [enviando, setEnviando] = useState(false);
  const segundos = useCuentaAtras(reserva.limite ?? 0);
  const vencida = segundos === 0;

  useEffect(() => {
    const d = dialogo.current!;
    if (!d.open) d.showModal();
  }, []);

  async function pagar(resultado: "APROBADO" | "RECHAZADO") {
    setError("");
    setEnviando(true);
    try {
      await api.pagar(sesion.token, reserva.id, resultado);
      alTerminar({
        tipo: "exito",
        texto: `Pago aprobado. Habitación ${reserva.habitacion} reservada del ${fechaLarga(reserva.entrada)} al ${fechaLarga(reserva.salida)}.`,
      });
    } catch (e) {
      if (e instanceof ErrorApi && e.estado === 401) return alCaducarSesion();
      // 402: rechazado. 409: vencida, cancelada o ya pagada desde otro sitio.
      if (e instanceof ErrorApi && (e.estado === 402 || e.estado === 409)) {
        return alTerminar({ tipo: "error", texto: `${e.message}.` });
      }
      setError(mensajeDe(e));
      setEnviando(false);
    }
  }

  return (
    <dialog ref={dialogo} onClose={alCerrar} aria-labelledby="titulo-pago">
      <div className="pago">
        <h2 id="titulo-pago">Paga para confirmar</h2>
        <p>
          Habitación {reserva.habitacion}, del {fechaLarga(reserva.entrada)} al {fechaLarga(reserva.salida)}.
        </p>
        {vencida ? (
          <p className="aviso error" role="alert">
            Se agotó el tiempo y la habitación ha quedado libre. Puedes volver a reservarla.
          </p>
        ) : (
          <>
            <p>
              La guardamos para ti durante{" "}
              <strong className="tiempo" role="timer">
                {minutos(segundos)}
              </strong>
            </p>
            <p className="secundario">Es una demostración: no se cobra nada ni se pide tarjeta.</p>
          </>
        )}
        {error && (
          <p className="aviso error" role="alert">
            {error}
          </p>
        )}
        <div className="acciones">
          {!vencida && (
            <button disabled={enviando} onClick={() => pagar("APROBADO")}>
              Pagar {precio(reserva.precioTotal)}
            </button>
          )}
          <button className="discreto" onClick={() => dialogo.current?.close()}>
            {vencida ? "Cerrar" : "Pagar más tarde"}
          </button>
        </div>
        {!vencida && (
          <button className="enlace" disabled={enviando} onClick={() => pagar("RECHAZADO")}>
            Simular un pago rechazado
          </button>
        )}
      </div>
    </dialog>
  );
}
