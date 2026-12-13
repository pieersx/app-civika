// Google comprueba la clave una vez por carga del script (que se reutiliza entre vistas) y llama a
// `gm_authFailure` una sola vez. Se recuerda aquí para que los mapas montados después arranquen en el fallo.

let autenticacionFallida = false

export function marcarFalloAutenticacion() {
  autenticacionFallida = true
}

export function huboFalloAutenticacion(): boolean {
  return autenticacionFallida
}

/** Solo para los tests: olvida un fallo anterior. */
export function reiniciarFalloAutenticacion() {
  autenticacionFallida = false
}
