import type { Session } from '@supabase/supabase-js'
import { leerUsuario } from '../lib/api'
import { supabase } from '../lib/supabase'
import { mfaAplazado } from './aplazarMfa'
import type { EstadoSesion, MotivoSinAcceso } from './contexto'

/** Nivel de autenticación (aal1 o aal2) que declara el token de acceso. */
export function nivelDelToken(token: string): string {
  try {
    const cuerpo = token.split('.')[1] ?? ''
    const json = atob(cuerpo.replace(/-/g, '+').replace(/_/g, '/'))
    return String((JSON.parse(json) as { aal?: unknown }).aal ?? 'aal1')
  } catch {
    return 'aal1'
  }
}

export type Resuelto = Exclude<EstadoSesion, { fase: 'cargando' | 'sin_sesion' | 'sin_acceso' }>

/**
 * Decide qué puede ver la sesión actual:
 *  1. lee la fila propia de `usuarios` (rol, entidad, activo);
 *  2. un ciudadano o una cuenta inactiva no entra;
 *  3. aal2 → panel; con factor TOTP verificado y aal1 → desafío; sin factor → alta,
 *     o panel con aal1 si eligió «Más tarde» en esta pestaña (ADR-27).
 * El rol sale siempre de la tabla, nunca del token.
 */
export async function resolverSesion(
  sesion: Session,
): Promise<Resuelto | { fase: 'sin_acceso'; motivo: MotivoSinAcceso }> {
  const usuario = await leerUsuario(sesion.user.id)
  if (!usuario) return { fase: 'sin_acceso', motivo: 'sin_perfil' }
  if (!usuario.activo) return { fase: 'sin_acceso', motivo: 'inactiva' }
  if (usuario.rol !== 'entidad' && usuario.rol !== 'moderador') return { fase: 'sin_acceso', motivo: 'ciudadano' }

  const usuarioPanel = { ...usuario, rol: usuario.rol, correo: sesion.user.email ?? '' }
  if (nivelDelToken(sesion.access_token) === 'aal2') return { fase: 'lista', usuario: usuarioPanel }

  // `totp` solo trae los factores verificados: uno a medio activar no cuenta.
  const { data, error } = await supabase().auth.mfa.listFactors()
  if (error) throw error
  const factor = data.totp[0]
  if (factor) return { fase: 'mfa_desafio', usuario: usuarioPanel, factorId: factor.id }
  if (mfaAplazado(usuario.id)) return { fase: 'lista', usuario: usuarioPanel, sinSegundoFactor: true }
  return { fase: 'mfa_alta', usuario: usuarioPanel }
}
