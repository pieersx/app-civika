import type { Session } from '@supabase/supabase-js'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { leerUsuario } from '../lib/api'
import { aplazarMfa } from './aplazarMfa'
import { resolverSesion } from './resolverSesion'

const listFactors = vi.fn()

vi.mock('../lib/api', () => ({ leerUsuario: vi.fn() }))
vi.mock('../lib/supabase', () => ({ supabase: () => ({ auth: { mfa: { listFactors } } }) }))

function token(aal: string): string {
  const cuerpo = btoa(JSON.stringify({ sub: 'u1', aal })).replace(/=+$/, '')
  return `x.${cuerpo}.y`
}

function sesion(aal = 'aal1'): Session {
  return { access_token: token(aal), user: { id: 'u1', email: 'u1@test.local' } } as Session
}

function factores(totp: { id: string }[]) {
  listFactors.mockResolvedValue({ data: { all: totp, totp, phone: [] }, error: null })
}

describe('resolverSesion', () => {
  beforeEach(() => {
    sessionStorage.clear()
    listFactors.mockReset()
    vi.mocked(leerUsuario).mockResolvedValue({ id: 'u1', nombre: 'Ana', rol: 'entidad', entidad_id: 1, activo: true })
  })

  it('sin factor verificado ofrece activarlo', async () => {
    factores([])
    expect(await resolverSesion(sesion())).toMatchObject({ fase: 'mfa_alta' })
  })

  it('sin factor y con «Más tarde» entra al panel con aal1, marcado', async () => {
    factores([])
    aplazarMfa('u1')
    expect(await resolverSesion(sesion())).toMatchObject({ fase: 'lista', sinSegundoFactor: true })
  })

  it('con un factor verificado pide el código aunque antes se eligiera «Más tarde»', async () => {
    factores([{ id: 'f1' }])
    aplazarMfa('u1')
    expect(await resolverSesion(sesion())).toMatchObject({ fase: 'mfa_desafio', factorId: 'f1' })
  })

  it('con aal2 entra al panel sin aviso', async () => {
    const estado = await resolverSesion(sesion('aal2'))
    expect(estado).toMatchObject({ fase: 'lista' })
    expect(estado).not.toHaveProperty('sinSegundoFactor', true)
    expect(listFactors).not.toHaveBeenCalled()
  })

  it('un ciudadano no entra', async () => {
    vi.mocked(leerUsuario).mockResolvedValue({ id: 'u1', nombre: 'Ana', rol: 'ciudadano', entidad_id: null, activo: true })
    expect(await resolverSesion(sesion())).toEqual({ fase: 'sin_acceso', motivo: 'ciudadano' })
  })
})
