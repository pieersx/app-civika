import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, within } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as api from '../lib/api'
import type { Indicadores as DatosIndicadores } from '../lib/tipos'
import { Indicadores } from './Indicadores'

vi.mock('../lib/api', () => ({ leerIndicadores: vi.fn() }))

const DATOS: DatosIndicadores = {
  desde: '2026-09-01',
  hasta: '2026-11-30',
  total: 52,
  abiertos: 10,
  en_atencion: 4,
  resueltos: 38,
  rechazados: 2,
  vencidos: 3,
  tiempo_promedio_dias: 4.2,
  pct_dentro_plazo: 71.1,
  por_categoria: [
    {
      categoria_id: 1,
      categoria: 'Residuos',
      plazo_objetivo_dias: 5,
      total: 24,
      resueltos: 18,
      vencidos: 1,
      tiempo_promedio_dias: 3.5,
      pct_dentro_plazo: 77.8,
    },
  ],
  por_zona: [
    {
      zona_id: 1,
      zona: 'Ciudad Universitaria UNMSM',
      total: 49,
      abiertos: 11,
      resueltos: 38,
      tiempo_promedio_dias: 4.2,
      pct_dentro_plazo: 71.1,
    },
  ],
  serie: [],
}

function mostrar() {
  const cliente = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={cliente}>
      <Indicadores />
    </QueryClientProvider>,
  )
}

/** Cifra y nota de un KPI, buscadas por su etiqueta. */
function kpi(region: HTMLElement, etiqueta: string) {
  const termino = within(region).getByText(etiqueta, { selector: 'dt' })
  return termino.parentElement!
}

describe('Indicadores', () => {
  beforeEach(() => {
    vi.mocked(api.leerIndicadores).mockReset().mockResolvedValue(DATOS)
  })

  it('pide 90 días por defecto, como Transparencia', async () => {
    mostrar()
    // El mes abreviado depende de la versión de ICU («sept», «set.»).
    expect(await screen.findByText(/^Del 1 \S+ 2026 al 30 nov\.? 2026, en hora de Lima\.$/)).toBeInTheDocument()
    expect(api.leerIndicadores).toHaveBeenCalledWith(90)
    expect(screen.getByRole('button', { name: '90 días' })).toHaveAttribute('aria-pressed', 'true')
  })

  it('los cuatro KPIs principales con las cifras del ADR-23', async () => {
    mostrar()
    const resumen = await screen.findByRole('region', { name: 'Resumen' })
    expect(kpi(resumen, 'Recibidos')).toHaveTextContent('52')
    expect(kpi(resumen, 'Resueltos')).toHaveTextContent('38')
    expect(kpi(resumen, 'Resueltos')).toHaveTextContent('73.1 % de los recibidos')
    expect(kpi(resumen, 'Dentro del plazo')).toHaveTextContent('71.1 %')
    expect(kpi(resumen, 'Tiempo promedio de atención')).toHaveTextContent('4.2 días')
    // Las definiciones quedan detrás del ícono «i», no como texto suelto.
    expect(screen.getByRole('button', { name: 'Qué es «Dentro del plazo»' })).toHaveAccessibleDescription(/dentro del plazo de su categoría/)
  })

  it('conserva la situación de la bandeja en una fila secundaria', async () => {
    mostrar()
    const situacion = await screen.findByRole('region', { name: 'Situación actual' })
    expect(kpi(situacion, 'Abiertos')).toHaveTextContent('10')
    expect(kpi(situacion, 'En atención')).toHaveTextContent('4')
    expect(kpi(situacion, 'Vencidos')).toHaveTextContent('3')
    expect(kpi(situacion, 'Rechazados')).toHaveTextContent('2')
  })

  it('por zona muestra las cifras de Transparencia y la regla de menos de 5', async () => {
    mostrar()
    const zona = await screen.findByRole('region', { name: 'Por zona' })
    expect(zona).toHaveTextContent('Ciudad Universitaria UNMSM')
    expect(zona).toHaveTextContent('38 resueltos · 71.1 % en plazo')
    const ayuda = within(zona).getByRole('button', { name: 'Sobre «Por zona»' })
    expect(ayuda).toHaveAccessibleDescription(/menos de 5 incidentes/)
    expect(ayuda).toHaveAccessibleDescription(/todas las entidades/)
  })

  it('una categoría sin resueltos muestra «–» en su porcentaje dentro del plazo', async () => {
    vi.mocked(api.leerIndicadores).mockResolvedValue({
      ...DATOS,
      por_categoria: [{ ...DATOS.por_categoria[0]!, resueltos: 0, tiempo_promedio_dias: null, pct_dentro_plazo: null }],
    })
    mostrar()
    const plazo = await screen.findByRole('list', { name: 'Porcentaje de resueltos dentro del plazo, por categoría' })
    expect(within(plazo).getByText('Residuos').nextElementSibling).toHaveTextContent('–')
    expect(plazo).toHaveTextContent('Plazo: 5 días')
  })

  it('títulos cortos y singular en «1 resuelto»', async () => {
    vi.mocked(api.leerIndicadores).mockResolvedValue({
      ...DATOS,
      por_categoria: [{ ...DATOS.por_categoria[0]!, resueltos: 1 }],
    })
    mostrar()
    expect(await screen.findByRole('region', { name: 'Plazo por categoría' })).toBeInTheDocument()
    expect(screen.getByRole('region', { name: 'Evolución semanal' })).toHaveTextContent('Sin datos en este periodo')
    expect(screen.getByRole('list', { name: 'Incidentes por categoría' })).toHaveTextContent('1 resuelto')
    expect(screen.getByRole('list', { name: 'Incidentes por categoría' })).not.toHaveTextContent('1 resueltos')
  })

  it('un periodo sin incidentes muestra una sola línea', async () => {
    vi.mocked(api.leerIndicadores).mockResolvedValue({ ...DATOS, total: 0 })
    mostrar()
    expect(await screen.findByText('Sin datos en este periodo')).toBeInTheDocument()
    expect(screen.queryByText(/Prueba con/)).not.toBeInTheDocument()
  })

  it('«Descargar CSV» baja el archivo del periodo', async () => {
    // jsdom no implementa createObjectURL ni revokeObjectURL.
    const crear = vi.fn<(blob: Blob) => string>(() => 'blob:csv')
    const revocar = vi.fn()
    Object.assign(URL, { createObjectURL: crear, revokeObjectURL: revocar })
    const enlaces: { download: string; href: string }[] = []
    const clic = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) {
      enlaces.push({ download: this.download, href: this.href })
    })

    try {
      mostrar()
      await screen.findByRole('region', { name: 'Resumen' })
      const boton = screen.getByRole('button', { name: 'Descargar CSV' })
      expect(boton).toBeEnabled()
      vi.useFakeTimers()
      fireEvent.click(boton)

      expect(enlaces).toEqual([{ download: 'indicadores-2026-09-01-a-2026-11-30.csv', href: 'blob:csv' }])
      const csv = await crear.mock.calls[0]![0].text()
      expect(csv).toContain('Zona,Ciudad Universitaria UNMSM,49,38,4.2,71.1')
      expect(revocar).not.toHaveBeenCalled()
      vi.runAllTimers()
      expect(revocar).toHaveBeenCalledWith('blob:csv')
    } finally {
      vi.useRealTimers()
      clic.mockRestore()
      Reflect.deleteProperty(URL, 'createObjectURL')
      Reflect.deleteProperty(URL, 'revokeObjectURL')
    }
  })
})
