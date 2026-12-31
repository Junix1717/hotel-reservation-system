import { useEffect, useRef, useState, type FormEvent } from "react";
import { api, mensajeDe } from "./api";
import { crearSesion, type Sesion } from "./sesion";

interface Props {
  aviso?: string;
  alEntrar: (sesion: Sesion) => void;
  alCerrar: () => void;
}

export function Cuenta({ aviso, alEntrar, alCerrar }: Props) {
  const dialogo = useRef<HTMLDialogElement>(null);
  const [nueva, setNueva] = useState(false);
  const [error, setError] = useState("");
  const [enviando, setEnviando] = useState(false);

  useEffect(() => {
    const d = dialogo.current!;
    if (!d.open) d.showModal();
  }, []);

  async function enviar(evento: FormEvent<HTMLFormElement>) {
    evento.preventDefault();
    const datos = new FormData(evento.currentTarget);
    const email = String(datos.get("email")).trim();
    const password = String(datos.get("password"));
    setError("");
    setEnviando(true);
    try {
      if (nueva) await api.registrar(String(datos.get("nombre")), email, password);
      const { token } = await api.entrar(email, password);
      alEntrar(crearSesion(token, email));
    } catch (e) {
      setError(mensajeDe(e));
      setEnviando(false);
    }
  }

  return (
    <dialog ref={dialogo} onClose={alCerrar} aria-labelledby="titulo-cuenta">
      <form onSubmit={enviar}>
        <h2 id="titulo-cuenta">{nueva ? "Crea tu cuenta" : "Entra en tu cuenta"}</h2>
        {aviso && <p>{aviso}</p>}
        {nueva && (
          <label>
            Nombre
            <input name="nombre" autoComplete="name" required maxLength={100} />
          </label>
        )}
        <label>
          Email
          <input name="email" type="email" autoComplete="email" required maxLength={254} />
        </label>
        <label>
          Contraseña
          <input
            name="password"
            type="password"
            autoComplete={nueva ? "new-password" : "current-password"}
            required
            minLength={nueva ? 8 : undefined}
            maxLength={72}
          />
          {nueva && <small>Mínimo 8 caracteres</small>}
        </label>
        {error && (
          <p className="aviso error" role="alert">
            {error}
          </p>
        )}
        <div className="acciones">
          <button type="submit" disabled={enviando}>
            {nueva ? "Crear cuenta" : "Entrar"}
          </button>
          <button type="button" className="discreto" onClick={() => dialogo.current?.close()}>
            Cerrar
          </button>
        </div>
        <button
          type="button"
          className="enlace"
          onClick={() => {
            setNueva(!nueva);
            setError("");
          }}
        >
          {nueva ? "Ya tengo cuenta" : "Crear una cuenta nueva"}
        </button>
      </form>
    </dialog>
  );
}
