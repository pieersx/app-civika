// «Más tarde» en la activación del segundo factor (ADR-27). Se recuerda solo en la
// pestaña (sessionStorage) y se olvida al cerrar sesión: al volver a entrar se ofrece de nuevo.
// No es una barrera de seguridad: la que manda es la base de datos (private.mfa_satisfecho).

const CLAVE = 'civika.mfa-aplazado'

export function mfaAplazado(usuarioId: string): boolean {
  try {
    return sessionStorage.getItem(CLAVE) === usuarioId
  } catch {
    return false
  }
}

export function aplazarMfa(usuarioId: string): void {
  try {
    sessionStorage.setItem(CLAVE, usuarioId)
  } catch {
    // Sin almacenamiento, la pantalla de activación se vuelve a ofrecer; no pasa nada más.
  }
}

export function olvidarAplazamientoMfa(): void {
  try {
    sessionStorage.removeItem(CLAVE)
  } catch {
    // Igual que arriba.
  }
}
