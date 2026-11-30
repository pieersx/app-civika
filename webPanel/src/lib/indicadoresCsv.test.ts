import { describe, expect, it } from 'vitest'
import { indicadoresACsv, nombreArchivoCsv } from './indicadoresCsv'
import type { Indicadores } from './tipos'

const DATOS: Indicadores = {
  desde: '2026-09-01',
  hasta: '2026-11-30',
  total: 52,
  abiertos: 10,
  en_atencion: 4,
  resueltos: 38,
  rechazados: 0,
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
    {
      categoria_id: 2,
      categoria: 'Pistas y veredas',
      plazo_objetivo_dias: 15,
      total: 3,
      resueltos: 0,
      vencidos: 0,
      tiempo_promedio_dias: null,
      pct_dentro_plazo: null,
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

describe('indicadoresACsv', () => {
  it('una fila por total, categoría y zona con las cifras del ADR-23', () => {
    const lineas = indicadoresACsv(DATOS).replace(/^\uFEFF/, '').split('\r\n')
    expect(lineas).toEqual([
      'desde,hasta,grupo,nombre,recibidos,resueltos,tiempo_promedio_dias,pct_dentro_plazo',
      '2026-09-01,2026-11-30,Total,Todas,52,38,4.2,71.1',
      '2026-09-01,2026-11-30,Categoría,Residuos,24,18,3.5,77.8',
      '2026-09-01,2026-11-30,Categoría,Pistas y veredas,3,0,,',
      '2026-09-01,2026-11-30,Zona,Ciudad Universitaria UNMSM,49,38,4.2,71.1',
      '',
    ])
  })

  it('empieza con BOM para que Excel lea las tildes', () => {
    expect(indicadoresACsv(DATOS).startsWith('\uFEFF')).toBe(true)
  })

  it('entrecomilla los nombres con comas o comillas', () => {
    const csv = indicadoresACsv({
      ...DATOS,
      por_categoria: [],
      por_zona: [{ ...DATOS.por_zona[0]!, zona: 'Lima, "Centro"' }],
    })
    expect(csv).toContain(',Zona,"Lima, ""Centro""",49,')
  })

  it('neutraliza los nombres que una hoja de cálculo tomaría por fórmula', () => {
    const csv = indicadoresACsv({ ...DATOS, por_categoria: [], por_zona: [{ ...DATOS.por_zona[0]!, zona: '=HYPERLINK("x")' }] })
    expect(csv).toContain(`,Zona,"'=HYPERLINK(""x"")",49,`)
  })

  it('acepta las cifras de la RPC aunque lleguen como texto', () => {
    const csv = indicadoresACsv({
      ...DATOS,
      total: '52' as unknown as number,
      tiempo_promedio_dias: '4.2' as unknown as number,
      por_categoria: [],
      por_zona: [],
    })
    expect(csv).toContain('Total,Todas,52,38,4.2,71.1')
  })

  it('deja vacía una cifra que no es un número en vez de escribir NaN o 0', () => {
    const csv = indicadoresACsv({
      ...DATOS,
      tiempo_promedio_dias: 'N/A' as unknown as number,
      pct_dentro_plazo: ' ' as unknown as number,
      por_categoria: [],
      por_zona: [],
    })
    expect(csv).toContain('Total,Todas,52,38,,\r\n')
  })
})

describe('nombreArchivoCsv', () => {
  it('lleva el periodo', () => {
    expect(nombreArchivoCsv(DATOS)).toBe('indicadores-2026-09-01-a-2026-11-30.csv')
  })
})
