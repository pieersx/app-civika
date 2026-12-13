/**
 * Con qué enlace de Supabase Auth llegó la persona al panel.
 *  - `confirmacion`: el de «confirma tu correo» que recibe quien se registra en la app. No es para el panel.
 *  - `recuperacion`: el de «Olvidé mi contraseña» del personal (vuelve a `/restablecer`).
 *  - `enlace_caducado`: un enlace que falló sin decir de qué tipo era (puede ser de registro o de recuperación).
 *  - `null`: entrada normal; supabase-js se encarga del resto.
 */
export type RetornoAuth =
  | { tipo: 'confirmacion'; caducado: boolean }
  | { tipo: 'recuperacion' }
  | { tipo: 'enlace_caducado' }
  | null

export const RUTA_CONFIRMADO = '/confirmado'
const RUTA_RESTABLECER = '/restablecer'
const TIPOS_REGISTRO = new Set(['signup', 'email'])

/**
 * Lee el hash y la query (flujo implícito o PKCE) sin tocar la URL.
 * En un error (`otp_expired`) Supabase no envía el `type`, y si el destino del enlace no está en las
 * *Redirect URLs* vuelve a la raíz (Site URL). Un error en `/confirmado` es de registro; uno en la raíz puede ser
 * de registro o de recuperación (la de la app no pide destino), así que se trata aparte.
 */
export function leerRetornoAuth(direccion: string | URL): RetornoAuth {
  const url = new URL(direccion)
  const parametros = new URLSearchParams(url.search)
  new URLSearchParams(url.hash.replace(/^#/, '')).forEach((valor, clave) => parametros.set(clave, valor))
  const ruta = url.pathname.replace(/\/+$/, '') || '/'
  const tipo = parametros.get('type')
  const conError = ['error', 'error_code', 'error_description'].some((clave) => parametros.has(clave))

  if (tipo === 'recovery' || ruta === RUTA_RESTABLECER) return { tipo: 'recuperacion' }
  if (ruta === RUTA_CONFIRMADO || (tipo !== null && TIPOS_REGISTRO.has(tipo))) {
    return { tipo: 'confirmacion', caducado: conError }
  }
  if (conError) return { tipo: 'enlace_caducado' }
  return null
}
