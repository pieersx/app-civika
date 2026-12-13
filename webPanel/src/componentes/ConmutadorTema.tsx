import { Check, Monitor, Moon, Sun, type LucideIcon } from 'lucide-react'
import { useEffect, useId, useRef, useState, type KeyboardEvent } from 'react'
import { cx } from '../lib/cx'
import { useTema, type Tema } from '../lib/tema'

const OPCIONES: { valor: Tema; etiqueta: string; icono: LucideIcon }[] = [
  { valor: 'sistema', etiqueta: 'Sistema', icono: Monitor },
  { valor: 'claro', etiqueta: 'Claro', icono: Sun },
  { valor: 'oscuro', etiqueta: 'Oscuro', icono: Moon },
]

interface Props {
  /** Hacia dónde se abre el menú: arriba en la barra lateral (va al pie), abajo en la cabecera móvil. */
  abrirHacia?: 'arriba' | 'abajo'
  /** Borde del botón con el que se alinea el menú. */
  alinear?: 'inicio' | 'fin'
  className?: string
}

/**
 * Botón de ícono con el modo vigente (sistema, claro u oscuro). Abre un menú de tres opciones con ícono y nombre;
 * la vigente lleva `aria-checked` y una marca. Teclado: flechas, Inicio, Fin, Enter y Escape (devuelve el foco).
 */
export function ConmutadorTema({ abrirHacia = 'arriba', alinear = 'inicio', className }: Props) {
  const [tema, cambiar] = useTema()
  const [abierto, setAbierto] = useState(false)
  const [tooltip, setTooltip] = useState(false)
  const raiz = useRef<HTMLDivElement>(null)
  const boton = useRef<HTMLButtonElement>(null)
  const opciones = useRef<(HTMLButtonElement | null)[]>([])
  const idMenu = useId()

  const vigente = OPCIONES.find((o) => o.valor === tema) ?? { valor: 'sistema', etiqueta: 'Sistema', icono: Monitor }
  const etiqueta = `Tema: ${vigente.etiqueta.toLowerCase()}`
  const IconoVigente = vigente.icono

  useEffect(() => {
    if (!abierto) return
    // Al abrir, el foco va a la opción vigente; luego lo mueven las flechas.
    opciones.current[OPCIONES.findIndex((o) => o.valor === tema)]?.focus()
  }, [abierto, tema])

  useEffect(() => {
    if (!abierto) return
    function fuera(evento: PointerEvent) {
      if (!raiz.current?.contains(evento.target as Node)) setAbierto(false)
    }
    document.addEventListener('pointerdown', fuera)
    return () => document.removeEventListener('pointerdown', fuera)
  }, [abierto])

  function abrir() {
    setTooltip(false)
    setAbierto(true)
  }

  function cerrar() {
    setAbierto(false)
    boton.current?.focus()
  }

  function elegir(valor: Tema) {
    cambiar(valor)
    cerrar()
  }

  function teclaBoton(evento: KeyboardEvent<HTMLButtonElement>) {
    if (evento.key === 'ArrowDown' || evento.key === 'ArrowUp') {
      evento.preventDefault()
      abrir()
    } else if (evento.key === 'Escape' && tooltip) {
      evento.stopPropagation()
      setTooltip(false)
    }
  }

  function enFoco(): number {
    return opciones.current.findIndex((o) => o === document.activeElement)
  }

  function elegirEnFoco() {
    const elegida = OPCIONES[enFoco()]
    if (elegida) elegir(elegida.valor)
  }

  function teclaMenu(evento: KeyboardEvent<HTMLDivElement>) {
    const actual = enFoco()
    const mover = (indice: number) => opciones.current[(indice + OPCIONES.length) % OPCIONES.length]?.focus()
    switch (evento.key) {
      case 'ArrowDown':
        mover(actual + 1)
        break
      case 'ArrowUp':
        mover(actual - 1)
        break
      case 'Home':
        mover(0)
        break
      case 'End':
        mover(OPCIONES.length - 1)
        break
      case 'Enter':
        elegirEnFoco()
        break
      case ' ':
        // Se elige al soltar (`onKeyUp`): si el foco volviera ya al botón, su «keyup» lo pulsaría y reabriría el menú.
        break
      case 'Escape':
        evento.stopPropagation()
        cerrar()
        break
      case 'Tab':
        // El foco vuelve al botón antes de que el navegador avance: Tab sigue desde ahí y no desde el inicio de la página.
        cerrar()
        return
      default:
        return
    }
    evento.preventDefault()
  }

  return (
    <div ref={raiz} className={cx('relative inline-flex', className)}>
      <button
        ref={boton}
        type="button"
        aria-label={etiqueta}
        aria-haspopup="menu"
        aria-expanded={abierto}
        aria-controls={abierto ? idMenu : undefined}
        onClick={() => (abierto ? setAbierto(false) : abrir())}
        onKeyDown={teclaBoton}
        onMouseEnter={() => !abierto && setTooltip(true)}
        onMouseLeave={() => setTooltip(false)}
        onFocus={(e) => !abierto && e.currentTarget.matches(':focus-visible') && setTooltip(true)}
        onBlur={() => setTooltip(false)}
        className="inline-grid size-11 shrink-0 place-items-center rounded-campo text-tinta-suave hover-tinta hover:text-tinta"
      >
        <IconoVigente aria-hidden="true" className="size-5" />
      </button>

      {/* Solo visual: el nombre accesible ya lo da `aria-label`. */}
      <span
        data-tooltip
        aria-hidden="true"
        className={cx(
          'pointer-events-none absolute z-40 w-max rounded-campo border border-borde bg-superficie px-3 py-2 text-xs text-tinta shadow-panel',
          abrirHacia === 'arriba' ? 'bottom-full mb-1' : 'top-full mt-1',
          alinear === 'inicio' ? 'left-0' : 'right-0',
          (!tooltip || abierto) && 'invisible',
        )}
      >
        {etiqueta}
      </span>

      {abierto && (
        <div
          id={idMenu}
          role="menu"
          aria-label="Tema"
          onKeyDown={teclaMenu}
          onKeyUp={(e) => {
            if (e.key !== ' ') return
            e.preventDefault()
            elegirEnFoco()
          }}
          className={cx(
            'absolute z-40 flex w-44 flex-col rounded-tarjeta border border-borde bg-superficie p-1 shadow-panel',
            abrirHacia === 'arriba' ? 'bottom-full mb-1' : 'top-full mt-1',
            alinear === 'inicio' ? 'left-0' : 'right-0',
          )}
        >
          {OPCIONES.map(({ valor, etiqueta: nombre, icono: Icono }, indice) => {
            const activa = tema === valor
            return (
              <button
                key={valor}
                ref={(nodo) => {
                  opciones.current[indice] = nodo
                }}
                type="button"
                role="menuitemradio"
                aria-checked={activa}
                tabIndex={-1}
                onClick={() => elegir(valor)}
                className={cx(
                  'flex min-h-11 items-center gap-3 rounded-campo px-3 text-sm font-bold',
                  activa ? 'tinte-verde text-verde' : 'text-tinta hover-tinta',
                )}
              >
                <Icono aria-hidden="true" className="size-5 shrink-0" />
                <span className="flex-1 text-left">{nombre}</span>
                {activa && <Check data-marca aria-hidden="true" className="size-4 shrink-0" strokeWidth={2.5} />}
              </button>
            )
          })}
        </div>
      )}
    </div>
  )
}
