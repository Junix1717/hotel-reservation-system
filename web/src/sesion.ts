export interface Sesion {
  token: string;
  email: string;
  admin: boolean;
}

const CLAVE = "sesion";

/** El rol solo decide qué textos se muestran; los permisos los comprueba siempre la API. */
export function crearSesion(token: string, email: string): Sesion {
  return { token, email, admin: contenido(token).rol === "ADMIN" };
}

/** sessionStorage: la sesión sobrevive a una recarga, pero termina al cerrar la pestaña. */
export function guardarSesion(sesion: Sesion | null) {
  if (sesion) sessionStorage.setItem(CLAVE, JSON.stringify(sesion));
  else sessionStorage.removeItem(CLAVE);
}

export function leerSesion(): Sesion | null {
  try {
    const sesion = JSON.parse(sessionStorage.getItem(CLAVE) ?? "null") as Sesion | null;
    return sesion && (contenido(sesion.token).exp ?? 0) * 1000 > Date.now() ? sesion : null;
  } catch {
    return null;
  }
}

function contenido(token: string): { rol?: string; exp?: number } {
  try {
    return JSON.parse(atob((token.split(".")[1] ?? "").replaceAll("-", "+").replaceAll("_", "/")));
  } catch {
    return {};
  }
}
