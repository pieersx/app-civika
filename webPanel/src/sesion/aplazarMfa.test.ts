import { beforeEach, describe, expect, it } from 'vitest'
import { aplazarMfa, mfaAplazado, olvidarAplazamientoMfa } from './aplazarMfa'

describe('aplazar el segundo factor', () => {
  beforeEach(() => sessionStorage.clear())

  it('por defecto no está aplazado', () => {
    expect(mfaAplazado('u1')).toBe(false)
  })

  it('se recuerda en la pestaña y solo para esa cuenta', () => {
    aplazarMfa('u1')
    expect(mfaAplazado('u1')).toBe(true)
    expect(mfaAplazado('u2')).toBe(false)
    expect(localStorage.length).toBe(0)
  })

  it('al cerrar sesión se olvida y se vuelve a ofrecer', () => {
    aplazarMfa('u1')
    olvidarAplazamientoMfa()
    expect(mfaAplazado('u1')).toBe(false)
  })
})
