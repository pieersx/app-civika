import { fireEvent, render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { Ayuda } from './ui'

function mostrar() {
  render(<Ayuda etiqueta="Qué es «Vencidos»">Abiertos que ya pasaron su plazo.</Ayuda>)
  return { boton: screen.getByRole('button', { name: 'Qué es «Vencidos»' }), texto: screen.getByRole('tooltip', { hidden: true }) }
}

describe('Ayuda', () => {
  it('el texto describe el botón para lectores de pantalla aunque esté cerrada', () => {
    const { boton, texto } = mostrar()
    expect(boton).toHaveAccessibleDescription('Abiertos que ya pasaron su plazo.')
    expect(texto).toHaveClass('invisible')
  })

  it('se abre con el foco y se cierra con Escape (WCAG 1.4.13)', () => {
    const { boton, texto } = mostrar()
    fireEvent.focus(boton)
    expect(texto).not.toHaveClass('invisible')
    fireEvent.keyDown(boton, { key: 'Escape' })
    expect(texto).toHaveClass('invisible')
  })

  it('sigue abierta mientras el cursor está sobre el texto', () => {
    const { boton, texto } = mostrar()
    fireEvent.mouseEnter(boton)
    fireEvent.mouseOver(texto)
    expect(texto).not.toHaveClass('invisible')
  })
})
