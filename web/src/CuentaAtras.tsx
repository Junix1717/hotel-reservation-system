import { useEffect, useState } from "react";

function restantes(limite: number) {
  return Math.max(0, Math.ceil((limite - Date.now()) / 1000));
}

/** Segundos que quedan hasta el límite; se detiene en cero. */
export function useCuentaAtras(limite: number) {
  const [, repintar] = useState(0);
  const segundos = restantes(limite);

  useEffect(() => {
    if (segundos === 0) return;
    const reloj = setInterval(() => repintar((n) => n + 1), 1000);
    return () => clearInterval(reloj);
  }, [segundos === 0]);

  return segundos;
}

export const minutos = (segundos: number) => `${Math.floor(segundos / 60)}:${String(segundos % 60).padStart(2, "0")}`;
