import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as api from '../lib/api'
import type { IncidentePanel } from '../lib/tipos'
import { ListaIncidentes } from './ListaIncidentes'

vi.mock('../lib/api', () => ({ listarIncidentes: vi.fn(), listarCategorias: vi.fn() }))

function incidente(parcial: Partial<IncidentePanel>): IncidentePanel {
  return {
    id: 'a',
    codigo: 'CVK-000001',
    titulo: 'Bache profundo',
    descripcion: null,
    categoria: 'Infraestructura vial',
    categoria_id: 1,
    estado: 'derivado',
    prioridad: 50,
    apoyos_count: 0,
    reportes_count: 1,
    denuncias_pendientes: 0,
    zona: 'Ciudad Universitaria',
    entidad_id: 1,
    entidad: 'Servicios Generales',
    direccion: null,
    lat: -12.05,
    lon: -77.08,
    version: 1,
    creado_en: new Date().toISOString(),
    cerrado_en: null,
    plazo_objetivo_dias: 7,
    ubicacion_simulada: false,
    duplicado_de: null,
    ...parcial,
  }
}

function mostrar(ruta = '/incidentes') {
  const cliente = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={cliente}>
      <MemoryRouter initialEntries={[ruta]}>
        <ListaIncidentes />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('ListaIncidentes', () => {
  beforeEach(() => {
    vi.mocked(api.listarCategorias).mockReset().mockResolvedValue([])
    vi.mocked(api.listarIncidentes)
      .mockReset()
      .mockResolvedValue([incidente({ id: '1' }), incidente({ id: '2', estado: 'en_atencion', codigo: 'CVK-000002' })])
  })

  it('oculta los chips de estado en 0, salvo «Todos»', async () => {
    mostrar()
    await screen.findByText('CVK-000002', { exact: false })
    const chips = within(screen.getByRole('group', { name: 'Filtrar por estado' })).getAllByRole('button')
    expect(chips.map((c) => c.textContent)).toEqual(['Todos2', 'Derivado1', 'En atención1'])
  })

  it('el chip activo se ve aunque esté en 0', async () => {
    mostrar('/incidentes?estado=resuelto')
    await screen.findByText('Ningún incidente coincide')
    expect(screen.getByRole('button', { name: /Resuelto/, pressed: true })).toHaveTextContent('0')
  })
})
