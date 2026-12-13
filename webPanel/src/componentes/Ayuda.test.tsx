import { fireEvent, render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { Ayuda } from './ui'

function mostrar() {
  render(<Ayuda etiqueta="Qué es «Vencidos»">Abiertos que ya pasaron su plazo.</Ayuda>)
  return { boton: screen.getByRole('button', { name: 'Qué es «Vencidos»' }), texto: screen.getByRole('tooltip', { hidden: true }) }
}

/** jsdom no maqueta: se simula dónde quedaría el globo abierto. */
function simularPosicion(izquierda: number, ancho: number) {
  return vi.spyOn(HTMLElement.prototype, 'getBoundingClientRect').mockImplementation(function (this: HTMLElement) {
    if (this.getAttribute('role') !== 'tooltip') return new DOMRect(0, 0, 0, 0)
    return new DOMRect(izquierda, 0, ancho, 40)
  })
}

afterEach(() => {
  vi.restoreAllMocks()
})

describe('Ayuda', () => {
  it('cerrada no ocupa espacio, pero el texto sigue describiendo el botón', () => {
    const { boton, texto } = mostrar()
    expect(boton).toHaveAccessibleDescription('Abiertos que ya pasaron su plazo.')
    // `hidden` (display: none) y no `invisible`: un globo invisible seguía ensanchando la página.
    expect(texto).toHaveClass('hidden')
    expect(texto).not.toHaveClass('invisible')
  })

  it('se abre con el foco y se cierra con Escape (WCAG 1.4.13)', () => {
    const { boton, texto } = mostrar()
    fireEvent.focus(boton)
    expect(texto).not.toHaveClass('hidden')
    fireEvent.keyDown(boton, { key: 'Escape' })
    expect(texto).toHaveClass('hidden')
  })

  it('sigue abierta mientras el cursor está sobre el texto', () => {
    const { boton, texto } = mostrar()
    fireEvent.mouseEnter(boton)
    fireEvent.mouseOver(texto)
    expect(texto).not.toHaveClass('hidden')
  })

  it('pegada al borde derecho, el globo se alinea a la derecha para no salirse de la pantalla', () => {
    simularPosicion(window.innerWidth - 100, 256)
    const { boton, texto } = mostrar()
    fireEvent.focus(boton)
    expect(texto).toHaveClass('right-0')
    expect(texto).not.toHaveClass('-translate-x-1/2')
  })

  it('pegada al borde izquierdo, se alinea a la izquierda', () => {
    simularPosicion(-80, 256)
    const { boton, texto } = mostrar()
    fireEvent.focus(boton)
    expect(texto).toHaveClass('left-0')
    expect(texto).not.toHaveClass('-translate-x-1/2')
  })

  it('con espacio, queda centrada bajo la «i»', () => {
    simularPosicion(200, 256)
    const { boton, texto } = mostrar()
    fireEvent.focus(boton)
    expect(texto).toHaveClass('-translate-x-1/2')
  })
})
