import { describe, expect, it } from 'vitest'
import { svgMarcador } from './marcadores'
import type { Familia } from './estados'

const FAMILIAS: Familia[] = ['abierto', 'en_atencion', 'resuelto', 'rechazado']

describe('svgMarcador', () => {
  it('cada familia tiene una forma distinta (el estado no depende solo del color)', () => {
    const formas = FAMILIAS.map((f) => svgMarcador(f, 30).split('</g>')[0])
    expect(new Set(formas).size).toBe(4)
  })

  it('cada familia tiene un glifo distinto', () => {
    const glifos = FAMILIAS.map((f) => svgMarcador(f, 30).split('</g>')[1])
    expect(new Set(glifos).size).toBe(4)
  })

  it('respeta el tamaño y se oculta a lectores de pantalla', () => {
    const svg = svgMarcador('resuelto', 34)
    expect(svg).toContain('width="34"')
    expect(svg).toContain('height="34"')
    expect(svg).toContain('aria-hidden="true"')
  })
})
