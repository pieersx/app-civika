// Carga perezosa de la API de JavaScript de Google Maps. Este módulo solo se importa
// (con `import()`) cuando una vista monta un mapa, así que el cargador y el script de
// Google no pesan en el resto del panel.
//
// CUOTA: el proyecto de Google tiene un tope de 300 cargas de mapa por día y cada
// `new google.maps.Map()` cuenta como una. Cargar el script y las librerías NO cuenta;
// solo crear la instancia. Por eso la promesa se guarda y el mapa lo crea cada vista
// una única vez.

import { importLibrary, setOptions } from '@googlemaps/js-api-loader'
import { configuracionMapa } from './config'

export interface LibreriasMapa {
  Map: typeof google.maps.Map
  AdvancedMarkerElement: typeof google.maps.marker.AdvancedMarkerElement
  LatLngBounds: typeof google.maps.LatLngBounds
}

let promesa: Promise<LibreriasMapa> | null = null

export function cargarGoogleMaps(): Promise<LibreriasMapa> {
  if (!configuracionMapa.disponible) return Promise.reject(new Error('Falta VITE_GOOGLE_MAPS_API_KEY'))
  if (!promesa) {
    setOptions({ key: configuracionMapa.claveMaps, v: 'weekly', language: 'es', region: 'PE' })
    promesa = Promise.all([importLibrary('maps'), importLibrary('marker'), importLibrary('core')])
      .then(([maps, marker, core]) => ({
        Map: maps.Map,
        AdvancedMarkerElement: marker.AdvancedMarkerElement,
        LatLngBounds: core.LatLngBounds,
      }))
      .catch((error: unknown) => {
        promesa = null // permite reintentar al volver a montar un mapa
        throw error
      })
  }
  return promesa
}
