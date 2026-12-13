import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { describe, expect, it, vi } from 'vitest'
import { ProveedorAvisos } from './componentes/ProveedorAvisos'
import Panel from './Panel'
import { ContextoSesion, type SesionApi, type UsuarioPanel } from './sesion/contexto'

vi.mock('./vistas/ListaIncidentes', () => ({ ListaIncidentes: () => <p>Lista</p> }))
vi.mock('./vistas/DetalleIncidente', () => ({ DetalleIncidente: () => null }))
vi.mock('./vistas/MapaGeneral', () => ({ MapaGeneral: () => null }))
vi.mock('./vistas/Moderacion', () => ({ Moderacion: () => null }))
vi.mock('./vistas/Indicadores', () => ({ Indicadores: () => null }))

const usuario: UsuarioPanel = {
  id: 'u1',
  nombre: 'Ana',
  rol: 'entidad',
  entidad_id: 1,
  activo: true,
  correo: 'ana@test.local',
}

function mostrar(sinSegundoFactor: boolean, activarSegundoFactor = vi.fn()) {
  const api: SesionApi = {
    estado: { fase: 'lista', usuario, sinSegundoFactor },
    cerrarSesion: vi.fn(),
    reintentar: vi.fn(),
    volverAlInicio: vi.fn(),
    recuperacion: false,
    terminarRecuperacion: vi.fn(),
    aplazarSegundoFactor: vi.fn(),
    activarSegundoFactor,
  }
  render(
    <ContextoSesion.Provider value={api}>
      <ProveedorAvisos>
        <MemoryRouter initialEntries={['/incidentes']}>
          <Panel />
        </MemoryRouter>
      </ProveedorAvisos>
    </ContextoSesion.Provider>,
  )
}

describe('Panel', () => {
  it('quien entró sin segundo factor puede ir a activarlo', async () => {
    const activar = vi.fn()
    mostrar(true, activar)
    const botones = screen.getAllByRole('button', { name: 'Activar segundo factor' })
    expect(botones.length).toBeGreaterThan(0)
    await userEvent.click(botones[0]!)
    expect(activar).toHaveBeenCalledOnce()
  })

  it('con el segundo factor no muestra la entrada', () => {
    mostrar(false)
    expect(screen.queryByRole('button', { name: 'Activar segundo factor' })).not.toBeInTheDocument()
  })
})
