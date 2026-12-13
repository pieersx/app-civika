// Mapa con la API de JavaScript de Google Maps. Los marcadores (AdvancedMarkerElement con
// contenido DOM propio) usan la forma de cada estado (triángulo, rombo, círculo, cuadrado)
// y son botones con nombre. Se agrupan con @googlemaps/markerclusterer.
//
// CUOTA CRÍTICA: el proyecto de Google tiene un tope de 300 cargas de mapa por día y cada
// `new google.maps.Map()` cuenta como una. Por eso:
//  - se crea UNA sola instancia por componente montado (efecto con dependencias vacías);
//  - los datos nuevos solo actualizan los marcadores, nunca recrean el mapa;
//  - no se monta ningún mapa oculto ni dentro de listas (úsalo solo en vistas de un único mapa);
//  - el tema se lee al crear el mapa: `colorScheme` no se puede cambiar después, y recrear el
//    mapa por un cambio de tema gastaría otra carga. El nuevo tema se aplica al reabrir la vista.

import type { MarkerClusterer } from '@googlemaps/markerclusterer'
import { ExternalLink, MapPinOff } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import { configuracionMapa } from '../lib/config'
import { huboFalloAutenticacion, marcarFalloAutenticacion } from '../lib/falloMapa'
import type { LibreriasMapa } from '../lib/googleMaps'
import { familiaDeEstado, etiquetaEstado } from '../lib/estados'
import { svgMarcador } from '../lib/marcadores'
import type { Estado } from '../lib/tipos'
import { EstadoVacio } from './ui'

export interface PuntoMapa {
  id: string
  lat: number
  lon: number
  estado: Estado
  etiqueta: string
}

interface MapaProps {
  puntos: PuntoMapa[]
  /** Nombre del mapa para lectores de pantalla. */
  etiqueta: string
  alElegir?: (id: string) => void
  zoom?: number
  tamanoMarcador?: number
  className?: string
}

declare global {
  interface Window {
    /** Google Maps la llama si rechaza la clave o el dominio (referer). */
    gm_authFailure?: () => void
  }
}

/** `red`: no cargó el script. `autenticacion`: Google rechazó la clave o el dominio. */
type Fallo = 'red' | 'autenticacion'

const CENTRO_PILOTO = { lat: -12.0575, lng: -77.0845 } // Ciudad Universitaria, UNMSM

function crearMarcador(punto: PuntoMapa, tamano: number, alElegir: (id: string) => void): HTMLElement {
  const boton = document.createElement('button')
  boton.type = 'button'
  boton.className = 'marcador-incidente'
  boton.setAttribute('aria-label', `${punto.etiqueta}. ${etiquetaEstado(punto.estado)}`)
  boton.title = `${punto.etiqueta} · ${etiquetaEstado(punto.estado)}`
  boton.innerHTML = svgMarcador(familiaDeEstado(punto.estado), tamano)
  boton.addEventListener('click', () => alElegir(punto.id))
  return boton
}

function esOscuro(): boolean {
  const manual = document.documentElement.getAttribute('data-theme')
  if (manual) return manual === 'dark'
  return window.matchMedia('(prefers-color-scheme: dark)').matches
}

interface Instancia {
  mapa: google.maps.Map
  libs: LibreriasMapa
}

export function Mapa({ puntos, etiqueta, alElegir, zoom = 16, tamanoMarcador = 30, className }: MapaProps) {
  const contenedor = useRef<HTMLDivElement>(null)
  const alElegirRef = useRef(alElegir)
  const agrupador = useRef<MarkerClusterer | null>(null)
  const yaEncuadrado = useRef(false)
  const [instancia, setInstancia] = useState<Instancia | null>(null)
  const [fallo, setFallo] = useState<Fallo | null>(() => (huboFalloAutenticacion() ? 'autenticacion' : null))
  const disponible = configuracionMapa.disponible

  useEffect(() => {
    alElegirRef.current = alElegir
  }, [alElegir])

  // 1) Crear el mapa UNA vez. Dependencias vacías a propósito: ver la nota de cuota arriba.
  // En StrictMode el primer efecto se cancela antes de crear nada, así que cuenta una sola carga.
  useEffect(() => {
    const elemento = contenedor.current
    if (!disponible || !elemento) return
    let cancelado = false
    void import('../lib/googleMaps')
      .then(({ cargarGoogleMaps }) => cargarGoogleMaps())
      .then((libs) => {
        if (cancelado) return
        const mapa = new libs.Map(elemento, {
          center: CENTRO_PILOTO,
          zoom,
          mapId: configuracionMapa.mapId, // obligatorio para AdvancedMarkerElement
          colorScheme: esOscuro() ? 'DARK' : 'LIGHT',
          gestureHandling: 'cooperative',
          mapTypeControl: false,
          streetViewControl: false,
          fullscreenControl: false,
        })
        setInstancia({ mapa, libs })
      })
      .catch(() => {
        if (!cancelado) setFallo('red')
      })
    return () => {
      cancelado = true
      setInstancia(null)
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps -- el zoom inicial se lee solo al crear el mapa
  }, [disponible])

  // Sin esto, un fallo de clave o de referer deja el aviso gris de Google (blanco en el tema oscuro).
  useEffect(() => {
    if (!disponible) return
    const anterior = window.gm_authFailure
    const alFallar = () => {
      marcarFalloAutenticacion()
      setFallo('autenticacion')
    }
    window.gm_authFailure = alFallar
    return () => {
      if (window.gm_authFailure === alFallar) window.gm_authFailure = anterior
    }
  }, [disponible])

  // 2) Actualizar marcadores sin tocar la instancia del mapa.
  useEffect(() => {
    if (!instancia) return
    const { mapa, libs } = instancia
    let cancelado = false
    const nuevos = puntos.map((punto) => {
      const marcador = new libs.AdvancedMarkerElement({
        position: { lat: punto.lat, lng: punto.lon },
        content: crearMarcador(punto, tamanoMarcador, (id) => alElegirRef.current?.(id)),
        title: punto.etiqueta,
      })
      return marcador
    })

    void import('@googlemaps/markerclusterer').then(({ MarkerClusterer }) => {
      if (cancelado) return
      agrupador.current ??= new MarkerClusterer({
        map: mapa,
        renderer: {
          render: ({ count, position }) => {
            const burbuja = document.createElement('div')
            burbuja.className = 'grupo-incidentes'
            burbuja.textContent = String(count)
            burbuja.setAttribute('role', 'img')
            burbuja.setAttribute('aria-label', `${count} incidentes agrupados. Acércate para verlos.`)
            return new libs.AdvancedMarkerElement({ position, content: burbuja })
          },
        },
      })
      agrupador.current.clearMarkers(true)
      agrupador.current.addMarkers(nuevos)
    })

    // Encuadre: un solo punto se centra siempre; varios se encuadran la primera vez
    // (los refrescos de datos no mueven la vista de quien ya está explorando).
    const unico = puntos.length === 1 ? puntos[0] : undefined
    if (unico) {
      mapa.setCenter({ lat: unico.lat, lng: unico.lon })
    } else if (puntos.length > 1 && !yaEncuadrado.current) {
      const limites = new libs.LatLngBounds()
      for (const p of puntos) limites.extend({ lat: p.lat, lng: p.lon })
      mapa.fitBounds(limites, 64)
      yaEncuadrado.current = true
    }

    return () => {
      cancelado = true
      for (const m of nuevos) m.map = null
    }
  }, [instancia, puntos, tamanoMarcador])

  // 3) Al desmontar, soltar el agrupador y los oyentes del mapa.
  useEffect(() => {
    return () => {
      agrupador.current?.setMap(null)
      agrupador.current = null
    }
  }, [])

  if (!disponible) {
    return (
      <div className={className} role="status">
        {/* Falta VITE_GOOGLE_MAPS_API_KEY: el dato técnico va en el README, no en pantalla. */}
        <EstadoVacio icono={MapPinOff} titulo="El mapa no está disponible" compacto>
          La ubicación aparece como texto.
        </EstadoVacio>
      </div>
    )
  }
  if (fallo) {
    // Con un solo punto (el detalle), la ubicación sigue a mano: coordenadas y enlace a Google Maps.
    const unico = puntos.length === 1 ? puntos[0] : undefined
    return (
      <div className={className} role="status">
        <EstadoVacio
          icono={MapPinOff}
          titulo="No pudimos cargar el mapa"
          compacto
          accion={
            unico && (
              <a
                href={`https://www.google.com/maps/search/?api=1&query=${unico.lat},${unico.lon}`}
                target="_blank"
                rel="noopener noreferrer"
                className="inline-flex min-h-11 items-center gap-1.5 text-sm font-bold text-terracota-texto underline underline-offset-2"
              >
                Abrir en Google Maps
                <ExternalLink aria-hidden="true" className="size-4" />
                <span className="sr-only">(se abre en otra pestaña)</span>
              </a>
            )
          }
        >
          {unico ? `${unico.lat.toFixed(5)}, ${unico.lon.toFixed(5)}` : fallo === 'red' ? 'Revisa tu conexión.' : undefined}
        </EstadoVacio>
      </div>
    )
  }
  return <div ref={contenedor} role="region" aria-label={etiqueta} className={className} />
}
