// SVG de los marcadores del mapa: forma + color + glifo por familia de estado, para que
// el estado nunca dependa solo del color. Solo constantes del código: ningún dato del
// servidor entra en el SVG.

import type { Familia } from './estados'

// Valores fijos de direccion-visual.md; el marcador vive fuera de React y no lee variables CSS.
const RELLENO: Record<Familia, string> = { abierto: '#D64545', en_atencion: '#E0A100', resuelto: '#2E8B57', rechazado: '#6B6560' }
const ICONO: Record<Familia, string> = { abierto: '#FFFFFF', en_atencion: '#1F1B16', resuelto: '#FFFFFF', rechazado: '#FFFFFF' }
const FORMA: Record<Familia, string> = {
  abierto: '<path d="M12 2.5 22.5 21h-21z"/>',
  en_atencion: '<path d="M12 1.5 22.5 12 12 22.5 1.5 12z"/>',
  resuelto: '<circle cx="12" cy="12" r="10"/>',
  rechazado: '<rect x="2.5" y="2.5" width="19" height="19" rx="2.5"/>',
}
const GLIFO: Record<Familia, string> = {
  abierto: '<path d="M12 9.5v5M12 17.6v.1"/>',
  en_atencion: '<path d="M7.6 12h.1M12 12h.1M16.4 12h.1"/>',
  resuelto: '<path d="m7.5 12.3 3 3 6-6.3"/>',
  rechazado: '<path d="m8.2 8.2 7.6 7.6m0-7.6-7.6 7.6"/>',
}

export function svgMarcador(familia: Familia, tamano: number): string {
  return (
    `<svg width="${tamano}" height="${tamano}" viewBox="0 0 24 24" aria-hidden="true">` +
    `<g fill="${RELLENO[familia]}" stroke="#1F1B16" stroke-width="1.5" stroke-linejoin="round">${FORMA[familia]}</g>` +
    `<g fill="none" stroke="${ICONO[familia]}" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round">${GLIFO[familia]}</g></svg>`
  )
}
