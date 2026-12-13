import type { Session } from '@supabase/supabase-js'
import { useQueryClient } from '@tanstack/react-query'
import { useCallback, useEffect, useMemo, useState, type ReactNode } from 'react'
import { supabase } from '../lib/supabase'
import { aplazarMfa, olvidarAplazamientoMfa } from './aplazarMfa'
import { ContextoSesion, type EstadoSesion, type MotivoSinAcceso, type SesionApi } from './contexto'
import { nivelDelToken, resolverSesion, type Resuelto } from './resolverSesion'

export function ProveedorSesion({ children }: { children: ReactNode }) {
  const clienteConsultas = useQueryClient()
  // `undefined`: todavía no sabemos si hay sesión guardada.
  const [sesion, setSesion] = useState<Session | null | undefined>(undefined)
  const [resuelto, setResuelto] = useState<{ clave: string; estado: Resuelto } | null>(null)
  const [sinAcceso, setSinAcceso] = useState<MotivoSinAcceso | null>(null)
  const [intento, setIntento] = useState(0)
  const [recuperacion, setRecuperacion] = useState(false)

  useEffect(() => {
    const { data } = supabase().auth.onAuthStateChange((evento, nueva) => {
      setSesion(nueva)
      if (evento === 'PASSWORD_RECOVERY') setRecuperacion(true)
      if (evento === 'SIGNED_OUT') {
        clienteConsultas.clear()
        olvidarAplazamientoMfa()
        setRecuperacion(false)
      }
    })
    return () => data.subscription.unsubscribe()
  }, [clienteConsultas])

  // La comprobación solo se repite si cambia la persona o el nivel (no en cada renovación del token).
  const usuarioId = sesion?.user.id ?? null
  const nivel = sesion ? nivelDelToken(sesion.access_token) : null
  const clave = usuarioId ? `${usuarioId}:${nivel}:${intento}` : null

  useEffect(() => {
    if (!clave) return
    let vigente = true
    void (async () => {
      const { data } = await supabase().auth.getSession()
      if (!vigente || !data.session) return
      try {
        const estado = await resolverSesion(data.session)
        if (!vigente) return
        if (estado.fase === 'sin_acceso') {
          setSinAcceso(estado.motivo)
          await supabase().auth.signOut({ scope: 'local' })
        } else {
          setResuelto({ clave, estado })
        }
      } catch (error) {
        if (vigente) setResuelto({ clave, estado: { fase: 'error', error } })
      }
    })()
    return () => {
      vigente = false
    }
  }, [clave])

  const cerrarSesion = useCallback(async () => {
    const { error } = await supabase().auth.signOut({ scope: 'local' })
    if (error) throw error
  }, [])

  const reintentar = useCallback(() => setIntento((n) => n + 1), [])
  const volverAlInicio = useCallback(() => setSinAcceso(null), [])

  const estado: EstadoSesion = useMemo(() => {
    if (sesion === undefined) return { fase: 'cargando' }
    if (sinAcceso) return { fase: 'sin_acceso', motivo: sinAcceso }
    if (sesion === null) return { fase: 'sin_sesion' }
    if (resuelto && resuelto.clave === clave) return resuelto.estado
    return { fase: 'cargando' }
  }, [sesion, sinAcceso, resuelto, clave])

  const terminarRecuperacion = useCallback(() => setRecuperacion(false), [])

  const aplazarSegundoFactor = useCallback(() => {
    if (!usuarioId) return
    aplazarMfa(usuarioId)
    setIntento((n) => n + 1)
  }, [usuarioId])

  const activarSegundoFactor = useCallback(() => {
    olvidarAplazamientoMfa()
    setIntento((n) => n + 1)
  }, [])

  const api: SesionApi = useMemo(
    () => ({
      estado,
      cerrarSesion,
      reintentar,
      volverAlInicio,
      recuperacion,
      terminarRecuperacion,
      aplazarSegundoFactor,
      activarSegundoFactor,
    }),
    [estado, cerrarSesion, reintentar, volverAlInicio, recuperacion, terminarRecuperacion, aplazarSegundoFactor, activarSegundoFactor],
  )

  return <ContextoSesion.Provider value={api}>{children}</ContextoSesion.Provider>
}
