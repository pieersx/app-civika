import { act, fireEvent, render, screen } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { ConmutadorTema } from './ConmutadorTema'

const CLAVE = 'civika-panel-tema'

function boton() {
  return screen.getByRole('button', { name: /^Tema:/ })
}

function abrir() {
  fireEvent.click(boton())
  return screen.getByRole('menu', { name: 'Tema' })
}

beforeEach(() => {
  localStorage.clear()
  document.documentElement.removeAttribute('data-theme')
})

afterEach(() => {
  localStorage.clear()
})

describe('ConmutadorTema', () => {
  it('es un solo botón de ícono que nombra el modo vigente', () => {
    render(<ConmutadorTema />)
    expect(boton()).toHaveAccessibleName('Tema: sistema')
    expect(boton()).toHaveAttribute('aria-haspopup', 'menu')
    expect(boton()).toHaveAttribute('aria-expanded', 'false')
    expect(boton()).toHaveTextContent('')
    expect(screen.queryByRole('menu')).not.toBeInTheDocument()
  })

  it('muestra el modo guardado', () => {
    localStorage.setItem(CLAVE, 'oscuro')
    render(<ConmutadorTema />)
    expect(boton()).toHaveAccessibleName('Tema: oscuro')
  })

  it('el menú tiene tres opciones con nombre y la vigente marcada', () => {
    localStorage.setItem(CLAVE, 'claro')
    render(<ConmutadorTema />)
    abrir()
    expect(boton()).toHaveAttribute('aria-expanded', 'true')
    const opciones = screen.getAllByRole('menuitemradio')
    expect(opciones.map((o) => o.textContent)).toEqual(['Sistema', 'Claro', 'Oscuro'])
    expect(screen.getByRole('menuitemradio', { name: 'Claro' })).toHaveAttribute('aria-checked', 'true')
    expect(screen.getByRole('menuitemradio', { name: 'Oscuro' })).toHaveAttribute('aria-checked', 'false')
    // La vigente lleva una marca visible, no solo color.
    expect(screen.getByRole('menuitemradio', { name: 'Claro' }).querySelector('[data-marca]')).not.toBeNull()
    expect(screen.getByRole('menuitemradio', { name: 'Oscuro' }).querySelector('[data-marca]')).toBeNull()
  })

  it('al abrir, el foco va a la opción vigente', () => {
    render(<ConmutadorTema />)
    abrir()
    expect(screen.getByRole('menuitemradio', { name: 'Sistema' })).toHaveFocus()
  })

  it('elegir una opción aplica el tema, lo guarda, cierra y devuelve el foco', () => {
    render(<ConmutadorTema />)
    abrir()
    fireEvent.click(screen.getByRole('menuitemradio', { name: 'Oscuro' }))
    expect(localStorage.getItem(CLAVE)).toBe('oscuro')
    expect(document.documentElement).toHaveAttribute('data-theme', 'dark')
    expect(screen.queryByRole('menu')).not.toBeInTheDocument()
    expect(boton()).toHaveAccessibleName('Tema: oscuro')
    expect(boton()).toHaveFocus()
  })

  it('volver a «Sistema» borra la preferencia guardada', () => {
    localStorage.setItem(CLAVE, 'claro')
    render(<ConmutadorTema />)
    abrir()
    fireEvent.click(screen.getByRole('menuitemradio', { name: 'Sistema' }))
    expect(localStorage.getItem(CLAVE)).toBeNull()
    expect(document.documentElement).not.toHaveAttribute('data-theme')
  })

  it('se navega con flechas, Inicio y Fin, y Enter elige', () => {
    render(<ConmutadorTema />)
    fireEvent.keyDown(boton(), { key: 'ArrowDown' })
    const menu = screen.getByRole('menu')
    expect(screen.getByRole('menuitemradio', { name: 'Sistema' })).toHaveFocus()
    fireEvent.keyDown(menu, { key: 'ArrowDown' })
    expect(screen.getByRole('menuitemradio', { name: 'Claro' })).toHaveFocus()
    fireEvent.keyDown(menu, { key: 'End' })
    expect(screen.getByRole('menuitemradio', { name: 'Oscuro' })).toHaveFocus()
    fireEvent.keyDown(menu, { key: 'ArrowDown' })
    expect(screen.getByRole('menuitemradio', { name: 'Sistema' })).toHaveFocus()
    fireEvent.keyDown(menu, { key: 'ArrowUp' })
    expect(screen.getByRole('menuitemradio', { name: 'Oscuro' })).toHaveFocus()
    fireEvent.keyDown(menu, { key: 'Home' })
    expect(screen.getByRole('menuitemradio', { name: 'Sistema' })).toHaveFocus()
    fireEvent.keyDown(menu, { key: 'ArrowDown' })
    fireEvent.keyDown(menu, { key: 'Enter' })
    expect(localStorage.getItem(CLAVE)).toBe('claro')
    expect(screen.queryByRole('menu')).not.toBeInTheDocument()
    expect(boton()).toHaveFocus()
  })

  it('Espacio elige al soltar la tecla, para que ese mismo «keyup» no reabra el menú', () => {
    render(<ConmutadorTema />)
    const menu = abrir()
    fireEvent.keyDown(menu, { key: 'End' })
    fireEvent.keyDown(menu, { key: ' ' })
    expect(screen.getByRole('menu')).toBeInTheDocument()
    fireEvent.keyUp(menu, { key: ' ' })
    expect(localStorage.getItem(CLAVE)).toBe('oscuro')
    expect(screen.queryByRole('menu')).not.toBeInTheDocument()
    expect(boton()).toHaveFocus()
  })

  it('Tab cierra el menú y deja el foco en el botón para seguir desde ahí', () => {
    render(<ConmutadorTema />)
    const menu = abrir()
    fireEvent.keyDown(menu, { key: 'Tab' })
    expect(screen.queryByRole('menu')).not.toBeInTheDocument()
    expect(boton()).toHaveFocus()
  })

  it('Escape cierra sin cambiar el tema y devuelve el foco al botón (WCAG 1.4.13)', () => {
    render(<ConmutadorTema />)
    const menu = abrir()
    fireEvent.keyDown(menu, { key: 'Escape' })
    expect(screen.queryByRole('menu')).not.toBeInTheDocument()
    expect(boton()).toHaveFocus()
    expect(localStorage.getItem(CLAVE)).toBeNull()
  })

  it('un clic fuera cierra el menú', () => {
    render(
      <div>
        <ConmutadorTema />
        <p>Fuera</p>
      </div>,
    )
    abrir()
    fireEvent.pointerDown(screen.getByText('Fuera'))
    expect(screen.queryByRole('menu')).not.toBeInTheDocument()
  })

  it('el tooltip aparece al pasar el cursor y se cierra con Escape', () => {
    render(<ConmutadorTema />)
    const ayuda = screen.getByText('Tema: sistema', { selector: '[data-tooltip]' })
    expect(ayuda).toHaveClass('invisible')
    fireEvent.mouseEnter(boton())
    expect(ayuda).not.toHaveClass('invisible')
    fireEvent.keyDown(boton(), { key: 'Escape' })
    expect(ayuda).toHaveClass('invisible')
  })

  it('sigue los cambios hechos en otra pestaña', () => {
    render(<ConmutadorTema />)
    act(() => {
      localStorage.setItem(CLAVE, 'claro')
      window.dispatchEvent(new StorageEvent('storage', { key: CLAVE }))
    })
    expect(boton()).toHaveAccessibleName('Tema: claro')
  })
})
