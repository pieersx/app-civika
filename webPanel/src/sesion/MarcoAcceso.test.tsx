import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { MarcoAcceso } from './MarcoAcceso'

describe('MarcoAcceso', () => {
  it('no ofrece selector de tema: antes de entrar, el panel sigue al sistema', () => {
    render(
      <MarcoAcceso titulo="Iniciar sesión">
        <p>Formulario</p>
      </MarcoAcceso>,
    )
    expect(screen.getByRole('heading', { name: 'Iniciar sesión' })).toBeInTheDocument()
    expect(screen.getByText('No es un canal de emergencias.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /tema/i })).not.toBeInTheDocument()
    expect(screen.queryByRole('group', { name: 'Tema' })).not.toBeInTheDocument()
  })
})
