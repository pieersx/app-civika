import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { ContextoSesion, type SesionApi } from './contexto'
import { AltaMfa, DesafioMfa } from './SegundoFactor'

const mfa = {
  listFactors: vi.fn().mockResolvedValue({ data: { all: [], totp: [], phone: [] }, error: null }),
  unenroll: vi.fn(),
  enroll: vi.fn().mockResolvedValue({
    data: { id: 'f1', totp: { qr_code: 'data:image/svg+xml;utf-8,<svg/>', secret: 'SECRETO' } },
    error: null,
  }),
  challengeAndVerify: vi.fn(),
}
vi.mock('../lib/supabase', () => ({ supabase: () => ({ auth: { mfa } }) }))

function conSesion(hijo: React.ReactNode, api: Partial<SesionApi> = {}) {
  const valor: SesionApi = {
    estado: { fase: 'cargando' },
    cerrarSesion: vi.fn(),
    reintentar: vi.fn(),
    volverAlInicio: vi.fn(),
    recuperacion: false,
    terminarRecuperacion: vi.fn(),
    aplazarSegundoFactor: vi.fn(),
    activarSegundoFactor: vi.fn(),
    ...api,
  }
  return render(<ContextoSesion.Provider value={valor}>{hijo}</ContextoSesion.Provider>)
}

describe('segundo factor', () => {
  it('la activación ofrece «Más tarde» y entra sin factor', async () => {
    const aplazarSegundoFactor = vi.fn()
    conSesion(<AltaMfa />, { aplazarSegundoFactor })
    await userEvent.click(await screen.findByRole('button', { name: 'Más tarde' }))
    expect(aplazarSegundoFactor).toHaveBeenCalledOnce()
    expect(screen.getByRole('button', { name: 'Activar y entrar' })).toBeInTheDocument()
  })

  it('con el factor ya activado pide el código, sin «Más tarde»', () => {
    conSesion(<DesafioMfa factorId="f1" />)
    expect(screen.getByRole('button', { name: 'Verificar código' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Más tarde' })).not.toBeInTheDocument()
  })
})
