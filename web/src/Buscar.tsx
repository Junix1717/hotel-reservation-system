import { useState, type FormEvent } from "react";
import type { ConSesion } from "./App";
import { api, ErrorApi, mensajeDe, type Fechas, type Habitacion, type Reserva } from "./api";
import { contar, fechaLarga, hoy, noches, precio, sumarDias } from "./formato";
import { Pago, type Aviso } from "./Pago";
import type { Sesion } from "./sesion";

/** Los resultados guardan su propia búsqueda: cambiar el formulario no altera lo que se reserva. */
interface Resultado {
  fechas: Fechas;
  personas: number;
  habitaciones: Habitacion[];
}

export function Buscar({ conSesion }: { conSesion: ConSesion }) {
  const [entrada, setEntrada] = useState(() => sumarDias(hoy(), 1));
  const [salida, setSalida] = useState(() => sumarDias(hoy(), 3));
  const [personas, setPersonas] = useState(2);
  const [resultado, setResultado] = useState<Resultado | null>(null);
  const [aviso, setAviso] = useState<Aviso | null>(null);
  const [ocupado, setOcupado] = useState(false);
  const [porPagar, setPorPagar] = useState<{ sesion: Sesion; reserva: Reserva } | null>(null);

  async function cargar(fechas: Fechas, cuantas: number) {
    setResultado({ fechas, personas: cuantas, habitaciones: await api.disponibles(fechas, cuantas) });
  }

  async function buscar(evento: FormEvent) {
    evento.preventDefault();
    setAviso(null);
    setOcupado(true);
    try {
      await cargar({ entrada, salida }, personas);
    } catch (e) {
      setResultado(null);
      setAviso({ tipo: "error", texto: mensajeDe(e) });
    } finally {
      setOcupado(false);
    }
  }

  async function reservar(sesion: Sesion, habitacion: Habitacion, { fechas, personas: cuantas }: Resultado) {
    setAviso(null);
    setOcupado(true);
    try {
      setPorPagar({ sesion, reserva: await api.reservar(sesion.token, habitacion.id, fechas) });
    } catch (e) {
      if (e instanceof ErrorApi && e.estado === 401) {
        setOcupado(false);
        conSesion((nueva) => reservar(nueva, habitacion, { fechas, personas: cuantas, habitaciones: [] }), { caducada: true });
        return;
      }
      const seAdelantaron = e instanceof ErrorApi && e.estado === 409;
      setAviso({
        tipo: "error",
        texto: seAdelantaron
          ? `Alguien acaba de reservar la habitación ${habitacion.numero}. Estas son las que siguen libres.`
          : mensajeDe(e),
      });
      if (!seAdelantaron) {
        setOcupado(false);
        return;
      }
    }
    // Retenida por ti o por otra persona, la habitación ya no está libre.
    await cargar(fechas, cuantas).catch(() => setResultado(null));
    setOcupado(false);
  }

  function cerrarPago(nuevo: Aviso | null) {
    setPorPagar(null);
    setAviso(nuevo);
    // Si no se pagó, la habitación puede volver a estar libre.
    if (resultado) cargar(resultado.fechas, resultado.personas).catch(() => setResultado(null));
  }

  return (
    <>
      <h1>Encuentra tu habitación</h1>
      <form className="busqueda" onSubmit={buscar}>
        <label>
          Entrada
          <input
            type="date"
            required
            min={hoy()}
            value={entrada}
            onChange={(e) => {
              const nueva = e.target.value;
              setEntrada(nueva);
              if (nueva && nueva >= salida) setSalida(sumarDias(nueva, 1));
            }}
          />
        </label>
        <label>
          Salida
          <input
            type="date"
            required
            min={sumarDias(entrada || hoy(), 1)}
            value={salida}
            onChange={(e) => setSalida(e.target.value)}
          />
        </label>
        <label>
          Personas
          <input
            type="number"
            required
            min={1}
            max={20}
            value={personas || ""}
            onChange={(e) => setPersonas(e.target.valueAsNumber || 0)}
          />
        </label>
        <button type="submit" disabled={ocupado}>
          Buscar
        </button>
      </form>

      <div aria-live="polite">
        {aviso && (
          <p className={`aviso ${aviso.tipo}`}>
            {aviso.texto} {aviso.tipo === "exito" && <a href="#reservas">Ver mis reservas</a>}
          </p>
        )}
      </div>

      {resultado && (
        <section aria-labelledby="titulo-resultado" aria-busy={ocupado}>
          <h2 id="titulo-resultado">
            {resultado.habitaciones.length === 0
              ? "No quedan habitaciones para esas fechas"
              : contar(resultado.habitaciones.length, "habitación libre", "habitaciones libres")}
          </h2>
          <p className="secundario">
            {fechaLarga(resultado.fechas.entrada)} a {fechaLarga(resultado.fechas.salida)} ·{" "}
            {contar(resultado.personas, "persona", "personas")}
          </p>
          {resultado.habitaciones.length === 0 && <p>Prueba con otras fechas o con menos personas.</p>}
          <ul className="habitaciones">
            {resultado.habitaciones.map((h) => {
              const n = noches(resultado.fechas.entrada, resultado.fechas.salida);
              return (
                <li key={h.id} className="habitacion">
                  <span className="placa" aria-hidden="true">
                    {h.numero}
                  </span>
                  <div className="descripcion">
                    <h3>
                      <span className="oculto">Habitación {h.numero}, </span>
                      {h.tipo}
                    </h3>
                    <p className="secundario">Hasta {contar(h.capacidad, "persona", "personas")}</p>
                  </div>
                  <p className="importe">
                    <strong>{precio(h.precioNoche * n)}</strong>
                    <span className="secundario">
                      {contar(n, "noche", "noches")} a {precio(h.precioNoche)}
                    </span>
                  </p>
                  <button
                    disabled={ocupado}
                    aria-label={`Reservar habitación ${h.numero}`}
                    onClick={() => conSesion((sesion) => reservar(sesion, h, resultado))}
                  >
                    Reservar
                  </button>
                </li>
              );
            })}
          </ul>
        </section>
      )}

      {porPagar && (
        <Pago
          {...porPagar}
          alTerminar={cerrarPago}
          alCaducarSesion={() => {
            const { reserva } = porPagar;
            setPorPagar(null);
            conSesion((sesion) => setPorPagar({ sesion, reserva }), { caducada: true });
          }}
          alCerrar={() => {
            const vencida = (porPagar.reserva.limite ?? 0) <= Date.now();
            cerrarPago(
              vencida
                ? null
                : { tipo: "exito", texto: `La habitación ${porPagar.reserva.habitacion} sigue guardada unos minutos, pendiente de pago.` },
            );
          }}
        />
      )}
    </>
  );
}
