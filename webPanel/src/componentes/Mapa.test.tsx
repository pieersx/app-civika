import { act, render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { reiniciarFalloAutenticacion } from '../lib/falloMapa'
import { Mapa, type PuntoMapa } from './Mapa'

vi.mock('../lib/config', () => ({ configuracionMapa: { disponible: true, claveMaps: 'clave', mapId: 'mapa' } }))
// La API de Google nunca termina de cargar en jsdom: el fallo llega por gm_authFailure.
vi.mock('../lib/googleMaps', () => ({ cargarGoogleMaps: () => new Promise(() => {}) }))

const PUNTO: PuntoMapa = { id: '1', lat: -12.056789, lon: -77.084321, estado: 'derivado', etiqueta: 'CVK-000001' }

afterEach(() => {
  delete window.gm_authFailure
  reiniciarFalloAutenticacion()
})

describe('Mapa', () => {
  it('si Google rechaza la clave muestra el fallo propio con las coordenadas y un enlace a Google Maps', () => {
    render(<Mapa puntos={[PUNTO]} etiqueta="Ubicación de CVK-000001" />)
    expect(screen.getByRole('region', { name: 'Ubicación de CVK-000001' })).toBeInTheDocument()
    expect(window.gm_authFailure).toBeTypeOf('function')

    act(() => window.gm_authFailure?.())

    expect(screen.queryByRole('region', { name: 'Ubicación de CVK-000001' })).not.toBeInTheDocument()
    expect(screen.getByText('No pudimos cargar el mapa')).toBeInTheDocument()
    expect(screen.getByText('-12.05679, -77.08432')).toBeInTheDocument()
    const enlace = screen.getByRole('link', { name: /Abrir en Google Maps/ })
    expect(enlace).toHaveAttribute('href', 'https://www.google.com/maps/search/?api=1&query=-12.056789,-77.084321')
    expect(enlace).toHaveAttribute('target', '_blank')
    expect(enlace).toHaveAttribute('rel', 'noopener noreferrer')
  })

  it('con varios puntos no hay una sola ubicación que abrir', () => {
    render(<Mapa puntos={[PUNTO, { ...PUNTO, id: '2' }]} etiqueta="Mapa de incidentes" />)
    act(() => window.gm_authFailure?.())
    expect(screen.getByText('No pudimos cargar el mapa')).toBeInTheDocument()
    expect(screen.queryByRole('link')).not.toBeInTheDocument()
  })

  it('un mapa montado después del fallo empieza ya en el fallo propio (Google avisa una sola vez por carga)', () => {
    const primero = render(<Mapa puntos={[PUNTO]} etiqueta="Mapa general" />)
    act(() => window.gm_authFailure?.())
    primero.unmount()
    render(<Mapa puntos={[PUNTO]} etiqueta="Ubicación de CVK-000001" />)
    expect(screen.queryByRole('region', { name: 'Ubicación de CVK-000001' })).not.toBeInTheDocument()
    expect(screen.getByText('No pudimos cargar el mapa')).toBeInTheDocument()
  })

  it('al desmontarse quita el manejador global', () => {
    const { unmount } = render(<Mapa puntos={[PUNTO]} etiqueta="Mapa" />)
    expect(window.gm_authFailure).toBeTypeOf('function')
    unmount()
    expect(window.gm_authFailure).toBeUndefined()
  })
})
