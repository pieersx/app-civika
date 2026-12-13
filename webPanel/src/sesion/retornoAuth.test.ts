import { describe, expect, it } from 'vitest'
import { leerRetornoAuth } from './retornoAuth'

const PANEL = 'https://civika-panel.vercel.app'

describe('leerRetornoAuth', () => {
  it('sin hash ni parámetros es el inicio normal', () => {
    expect(leerRetornoAuth(`${PANEL}/`)).toBeNull()
    expect(leerRetornoAuth(`${PANEL}/incidentes?estado=nuevo`)).toBeNull()
  })

  it('la confirmación de registro (flujo implícito) es «correo confirmado»', () => {
    expect(leerRetornoAuth(`${PANEL}/#access_token=a&expires_in=3600&refresh_token=r&token_type=bearer&type=signup`)).toEqual({
      tipo: 'confirmacion',
      caducado: false,
    })
    expect(leerRetornoAuth(`${PANEL}/#access_token=a&type=email`)).toEqual({ tipo: 'confirmacion', caducado: false })
  })

  it('reconoce el tipo de registro también en la query (PKCE y token_hash)', () => {
    expect(leerRetornoAuth(`${PANEL}/?token_hash=abc&type=signup`)).toEqual({ tipo: 'confirmacion', caducado: false })
    expect(leerRetornoAuth(`${PANEL}/confirmado?code=123`)).toEqual({ tipo: 'confirmacion', caducado: false })
  })

  it('la ruta /confirmado abierta directamente muestra la confirmación', () => {
    expect(leerRetornoAuth(`${PANEL}/confirmado`)).toEqual({ tipo: 'confirmacion', caducado: false })
    expect(leerRetornoAuth(`${PANEL}/confirmado/`)).toEqual({ tipo: 'confirmacion', caducado: false })
  })

  it('un enlace de registro caducado o ya usado es «confirmación caducada»', () => {
    expect(leerRetornoAuth(`${PANEL}/#error=access_denied&error_code=otp_expired&type=signup`)).toEqual({
      tipo: 'confirmacion',
      caducado: true,
    })
    expect(leerRetornoAuth(`${PANEL}/confirmado#error=access_denied&error_code=otp_expired`)).toEqual({
      tipo: 'confirmacion',
      caducado: true,
    })
    expect(leerRetornoAuth(`${PANEL}/confirmado?error=access_denied&error_code=otp_expired`)).toEqual({
      tipo: 'confirmacion',
      caducado: true,
    })
  })

  it('un error en la raíz sin tipo es ambiguo (registro o recuperación): enlace caducado genérico', () => {
    expect(
      leerRetornoAuth(`${PANEL}/#error=access_denied&error_code=otp_expired&error_description=Email+link+is+invalid+or+has+expired`),
    ).toEqual({ tipo: 'enlace_caducado' })
    expect(leerRetornoAuth(`${PANEL}/?error=access_denied&error_code=otp_expired`)).toEqual({ tipo: 'enlace_caducado' })
  })

  it('la recuperación de contraseña sigue su flujo, válida o caducada', () => {
    expect(leerRetornoAuth(`${PANEL}/restablecer#access_token=a&type=recovery`)).toEqual({ tipo: 'recuperacion' })
    expect(leerRetornoAuth(`${PANEL}/#access_token=a&type=recovery`)).toEqual({ tipo: 'recuperacion' })
    expect(leerRetornoAuth(`${PANEL}/restablecer#error=access_denied&error_code=otp_expired`)).toEqual({ tipo: 'recuperacion' })
    expect(leerRetornoAuth(`${PANEL}/restablecer`)).toEqual({ tipo: 'recuperacion' })
  })

  it('otros enlaces de Auth sin error siguen el flujo normal', () => {
    expect(leerRetornoAuth(`${PANEL}/#access_token=a&type=magiclink`)).toBeNull()
  })
})
