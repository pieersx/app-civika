import { render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import { App } from '../App'
import { CorreoConfirmado, EnlaceCaducado } from './CorreoConfirmado'
import { InicioSesion } from './InicioSesion'

afterEach(() => window.history.replaceState(null, '', '/'))

describe('CorreoConfirmado', () => {
  it('confirma el correo y manda a la app, con el foco en el título', () => {
    render(<CorreoConfirmado caducado={false} />)
    const titulo = screen.getByRole('heading', { level: 1, name: 'Correo confirmado' })
    expect(titulo).toHaveFocus()
    expect(screen.getByText('Ya puedes iniciar sesión en la app Cívika.')).toBeInTheDocument()
    expect(document.title).toBe('Correo confirmado · Cívika')
    expect(screen.queryByText(/no tiene acceso al panel/i)).not.toBeInTheDocument()
    expect(screen.queryByRole('textbox')).not.toBeInTheDocument()
  })

  it('si el enlace caducó o ya se usó, lo dice sin hablar de contraseñas', () => {
    render(<CorreoConfirmado caducado />)
    expect(screen.getByRole('heading', { level: 1 })).toHaveFocus()
    expect(screen.getByText('Este enlace ya se usó o caducó. Si ya confirmaste, inicia sesión en la app.')).toBeInTheDocument()
    expect(screen.queryByText(/contraseña/i)).not.toBeInTheDocument()
  })

  it('el enlace caducado sin tipo sirve para registro y recuperación, y lleva al inicio del panel', () => {
    render(<EnlaceCaducado />)
    expect(screen.getByRole('heading', { level: 1, name: 'Enlace no válido' })).toHaveFocus()
    expect(screen.getByText(/Este enlace ya se usó o caducó\./)).toBeInTheDocument()
    expect(screen.getByText(/pide uno nuevo/i)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Ir al inicio de sesión del panel' })).toHaveAttribute('href', '/')
  })

  it('la App muestra la confirmación sin pasar por el inicio de sesión del panel', () => {
    render(<App retornoAuth={{ tipo: 'confirmacion', caducado: true }} />)
    expect(screen.getByText('Este enlace ya se usó o caducó. Si ya confirmaste, inicia sesión en la app.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Iniciar sesión' })).not.toBeInTheDocument()
  })
})

describe('InicioSesion tras un enlace', () => {
  it('el enlace de recuperación caducado sigue avisando en /restablecer', () => {
    window.history.replaceState(null, '', '/restablecer#error=access_denied&error_code=otp_expired')
    render(<InicioSesion />)
    expect(screen.getByText('El enlace para cambiar la contraseña caducó o ya se usó. Pide uno nuevo.')).toBeInTheDocument()
  })

  it('sin enlace no muestra ningún aviso', () => {
    render(<InicioSesion />)
    expect(screen.queryByText(/caducó/)).not.toBeInTheDocument()
  })
})
