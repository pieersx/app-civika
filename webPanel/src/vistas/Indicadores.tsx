import { ChartColumn, Download } from 'lucide-react'
import { useState, type ReactNode } from 'react'
import { Ayuda, Boton, Cargando, ErrorVista, EstadoVacio, Esqueleto, Tarjeta } from '../componentes/ui'
import { useIndicadores } from '../lib/consultas'
import { cx } from '../lib/cx'
import { formatearDia, formatearSemana } from '../lib/fechas'
import { indicadoresACsv, nombreArchivoCsv } from '../lib/indicadoresCsv'
import type { Indicadores as DatosIndicadores, PuntoSerie } from '../lib/tipos'
import { Encabezado } from './Encabezado'

const PERIODOS = [30, 90, 180] as const

// Los números de las RPC (count, round) llegan como número en json; se normalizan por si llegan como texto.
const num = (valor: unknown): number => Number(valor ?? 0)

function dias(valor: number | null): string {
  if (valor === null) return '–'
  return `${valor.toLocaleString('es-PE', { maximumFractionDigits: 1 })} ${valor === 1 ? 'día' : 'días'}`
}

function textoResueltos(n: number): string {
  return n === 1 ? '1 resuelto' : `${n} resueltos`
}

function porcentaje(valor: number | null): string {
  return valor === null ? '–' : `${valor.toLocaleString('es-PE', { maximumFractionDigits: 1 })} %`
}

/** KPI principal (fila «Resumen», como el tablero PanelIndicadores) o secundario, más pequeño. */
function Kpi({
  etiqueta,
  valor,
  nota,
  ayuda,
  secundario = false,
}: {
  etiqueta: string
  valor: string
  /** Dato visible bajo la cifra. */
  nota?: string
  /** Definición de la cifra, detrás de un ícono «i». */
  ayuda?: string
  secundario?: boolean
}) {
  return (
    <div className={cx('flex flex-col gap-1 rounded-tarjeta border border-borde bg-superficie', secundario ? 'px-4 py-3' : 'p-4')}>
      {/* El ícono «i» mide 44 px: el margen negativo evita que agrande la tarjeta. Sin ícono no hace falta. */}
      <dt className={cx('flex items-center text-sm text-tinta-suave', ayuda && '-my-3', !secundario && 'font-bold')}>
        {etiqueta}
        {ayuda && <Ayuda etiqueta={`Qué es «${etiqueta}»`}>{ayuda}</Ayuda>}
      </dt>
      <dd className={cx('font-titulo font-bold text-tinta', secundario ? 'text-encabezado' : 'text-cifra')}>{valor}</dd>
      {nota && <dd className="text-xs text-tinta-suave">{nota}</dd>}
    </div>
  )
}

interface FilaBarra {
  clave: string | number
  etiqueta: string
  /** Largo de la barra; `null` deja la barra vacía. */
  valor: number | null
  /** Cifra escrita junto a la etiqueta; por defecto, el valor. */
  texto?: string
  detalle?: string
}

/** Barras horizontales de una sola serie. El valor va escrito, así que no depende del color. */
function Barras({ filas, descripcion, maximo }: { filas: FilaBarra[]; descripcion: string; maximo?: number }) {
  const tope = maximo ?? Math.max(...filas.map((f) => f.valor ?? 0), 1)
  return (
    <ul aria-label={descripcion} className="flex flex-col gap-3">
      {filas.map((fila) => {
        const valor = fila.valor ?? 0
        return (
          <li key={fila.clave}>
            <div className="flex items-baseline justify-between gap-3 text-sm">
              <span className="min-w-0 truncate font-bold text-tinta">{fila.etiqueta}</span>
              <span className="shrink-0 font-bold text-tinta">{fila.texto ?? valor}</span>
            </div>
            <div className="mt-1 h-3 rounded-[4px] bg-borde" aria-hidden="true">
              <div className="h-full rounded-[4px] bg-datos" style={{ width: `${(valor / tope) * 100}%`, minWidth: valor > 0 ? 4 : 0 }} />
            </div>
            {fila.detalle && <p className="mt-0.5 text-xs text-tinta-suave">{fila.detalle}</p>}
          </li>
        )
      })}
    </ul>
  )
}

/** Serie semanal: creados (relleno sólido) frente a resueltos (rayado). Distintos por textura, no solo por color. */
function SerieSemanal({ serie }: { serie: PuntoSerie[] }) {
  const alto = 180
  const ancho = 640
  const margenIzq = 28
  const margenInf = 28
  const maximo = Math.max(...serie.flatMap((p) => [num(p.creados), num(p.resueltos)]), 1)
  const tope = Math.max(Math.ceil(maximo / 2) * 2, 2)
  const paso = (ancho - margenIzq) / serie.length
  const barra = Math.min(paso / 2 - 4, 22)
  const y = (v: number) => alto - margenInf - (v / tope) * (alto - margenInf - 8)

  return (
    <div>
      <ul className="mb-2 flex flex-wrap gap-x-5 gap-y-1 text-sm text-tinta" aria-label="Leyenda">
        <li className="inline-flex items-center gap-2">
          <span aria-hidden="true" className="size-3.5 rounded-[3px] bg-datos" />
          Creados
        </li>
        <li className="inline-flex items-center gap-2">
          <svg aria-hidden="true" width="14" height="14">
            <rect x="1" y="1" width="12" height="12" rx="3" fill="url(#rayas)" stroke="var(--datos)" strokeWidth="2" />
          </svg>
          Resueltos
        </li>
      </ul>
      {/* En pantallas estrechas el gráfico no se encoge hasta volverse ilegible: se desplaza dentro de su tarjeta. */}
      <div tabIndex={0} role="group" aria-label="Gráfico semanal" className="overflow-x-auto rounded-campo">
        <svg viewBox={`0 0 ${ancho} ${alto}`} role="img" aria-label="Incidentes creados y resueltos por semana. Los datos están en la tabla de abajo." className="h-auto w-full min-w-[32rem]">
          <defs>
            <pattern id="rayas" width="6" height="6" patternUnits="userSpaceOnUse" patternTransform="rotate(45)">
              <rect width="6" height="6" fill="var(--superficie)" />
              <rect width="3" height="6" fill="var(--datos)" />
            </pattern>
          </defs>
          {[0, tope / 2, tope].map((marca) => (
            <g key={marca}>
              <line x1={margenIzq} x2={ancho} y1={y(marca)} y2={y(marca)} stroke="var(--borde)" strokeWidth="1" />
              <text x={margenIzq - 6} y={y(marca) + 4} textAnchor="end" fontSize="11" fill="var(--tinta-suave)">
                {marca}
              </text>
            </g>
          ))}
          {serie.map((punto, i) => {
            const x0 = margenIzq + i * paso + paso / 2
            const creados = num(punto.creados)
            const resueltos = num(punto.resueltos)
            return (
              <g key={punto.semana}>
                <rect x={x0 - barra - 1} y={y(creados)} width={barra} height={alto - margenInf - y(creados)} rx="3" fill="var(--datos)" />
                <rect x={x0 + 1} y={y(resueltos)} width={barra} height={alto - margenInf - y(resueltos)} rx="3" fill="url(#rayas)" stroke="var(--datos)" strokeWidth="1.5" />
                <text x={x0} y={alto - 10} textAnchor="middle" fontSize="11" fill="var(--tinta-suave)">
                  {formatearSemana(punto.semana)}
                </text>
              </g>
            )
          })}
        </svg>
      </div>
      <details className="mt-2">
        <summary className="inline-flex min-h-11 items-center text-sm font-bold text-terracota-texto">Ver los datos en una tabla</summary>
        <div className="overflow-x-auto">
          <table className="mt-1 w-full text-left text-sm">
            <caption className="sr-only">Incidentes creados y resueltos por semana</caption>
            <thead>
              <tr className="border-b border-borde text-tinta-suave">
                <th scope="col" className="py-2 pr-4 font-bold">Semana del</th>
                <th scope="col" className="py-2 pr-4 text-right font-bold">Creados</th>
                <th scope="col" className="py-2 text-right font-bold">Resueltos</th>
              </tr>
            </thead>
            <tbody>
              {serie.map((p) => (
                <tr key={p.semana} className="border-b border-borde last:border-0">
                  <th scope="row" className="py-2 pr-4 font-normal">{formatearDia(p.semana)}</th>
                  <td className="py-2 pr-4 text-right">{num(p.creados)}</td>
                  <td className="py-2 text-right">{num(p.resueltos)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </details>
    </div>
  )
}

function Seccion({ titulo, id, ayuda, children }: { titulo: string; id: string; ayuda?: string; children: ReactNode }) {
  return (
    <Tarjeta className="p-4" aria-labelledby={id}>
      <div className="mb-4 flex items-center">
        <h2 id={id} className="font-titulo text-titular font-semibold">
          {titulo}
        </h2>
        {ayuda && <Ayuda etiqueta={`Sobre «${titulo}»`}>{ayuda}</Ayuda>}
      </div>
      {children}
    </Tarjeta>
  )
}

function Contenido({ datos }: { datos: DatosIndicadores }) {
  const total = num(datos.total)
  if (total === 0) {
    return (
      <Tarjeta>
        <EstadoVacio icono={ChartColumn} titulo="Sin datos en este periodo" />
      </Tarjeta>
    )
  }
  const serie = datos.serie ?? []
  const resueltos = num(datos.resueltos)
  const pctResueltos = Math.round((resueltos / total) * 1000) / 10
  return (
    <div className="flex flex-col gap-5">
      {/* Las cuatro cifras de Transparencia (ADR-23), con las mismas definiciones que indicadores_publicos. */}
      <section aria-label="Resumen">
        <dl className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
          <Kpi etiqueta="Recibidos" valor={String(total)} ayuda="Incidentes creados en el periodo." />
          <Kpi etiqueta="Resueltos" valor={String(resueltos)} nota={`${porcentaje(pctResueltos)} de los recibidos`} />
          <Kpi etiqueta="Dentro del plazo" valor={porcentaje(datos.pct_dentro_plazo)} ayuda="De los resueltos, los que se resolvieron dentro del plazo de su categoría." />
          <Kpi etiqueta="Tiempo promedio de atención" valor={dias(datos.tiempo_promedio_dias)} ayuda="Días entre el reporte y la resolución." />
        </dl>
      </section>

      <section aria-label="Situación actual">
        <dl className="grid grid-cols-2 gap-3 xl:grid-cols-4">
          <Kpi secundario etiqueta="Abiertos" valor={String(num(datos.abiertos))} ayuda="Reportados, en revisión o derivados." />
          <Kpi secundario etiqueta="En atención" valor={String(num(datos.en_atencion))} />
          <Kpi secundario etiqueta="Vencidos" valor={String(num(datos.vencidos))} ayuda="Abiertos que ya pasaron su plazo." />
          <Kpi secundario etiqueta="Rechazados" valor={String(num(datos.rechazados))} />
        </dl>
      </section>

      <div className="grid gap-5 lg:grid-cols-2">
        <Seccion titulo="Incidentes por categoría" id="por-categoria">
          <Barras
            descripcion="Incidentes por categoría"
            filas={datos.por_categoria.map((c) => ({
              clave: c.categoria_id,
              etiqueta: c.categoria,
              valor: num(c.total),
              detalle: textoResueltos(num(c.resueltos)),
            }))}
          />
        </Seccion>
        <Seccion
          titulo="Plazo por categoría"
          id="plazo-categoria"
          ayuda="Porcentaje de resueltos dentro del plazo. «–»: la categoría aún no tiene resueltos en el periodo."
        >
          <Barras
            descripcion="Porcentaje de resueltos dentro del plazo, por categoría"
            maximo={100}
            filas={datos.por_categoria.map((c) => ({
              clave: c.categoria_id,
              etiqueta: c.categoria,
              valor: c.pct_dentro_plazo === null ? null : num(c.pct_dentro_plazo),
              texto: porcentaje(c.pct_dentro_plazo),
              detalle: `Plazo: ${c.plazo_objetivo_dias} días`,
            }))}
          />
        </Seccion>
      </div>

      <Seccion
        titulo="Por zona"
        id="por-zona"
        ayuda="Transparencia publica estas cifras con los últimos 90 días de todas las entidades. Una zona con menos de 5 incidentes no muestra cifras."
      >
        <Barras
          descripcion="Incidentes por zona"
          filas={datos.por_zona.map((z) => ({
            clave: z.zona_id,
            etiqueta: z.zona,
            valor: num(z.total),
            detalle: `${textoResueltos(num(z.resueltos))} · ${porcentaje(z.pct_dentro_plazo)} en plazo`,
          }))}
        />
      </Seccion>

      <Seccion titulo="Evolución semanal" id="serie">
        {serie.length === 0 ? <EstadoVacio titulo="Sin datos en este periodo" compacto /> : <SerieSemanal serie={serie} />}
      </Seccion>
    </div>
  )
}

/** Descarga el CSV sin librerías: un Blob y un enlace temporal. */
function descargarCsv(datos: DatosIndicadores) {
  const url = URL.createObjectURL(new Blob([indicadoresACsv(datos)], { type: 'text/csv;charset=utf-8' }))
  const enlace = document.createElement('a')
  enlace.href = url
  enlace.download = nombreArchivoCsv(datos)
  document.body.append(enlace)
  enlace.click()
  enlace.remove()
  // Safari empieza la descarga después del clic: revocar en el acto puede dejarla vacía.
  setTimeout(() => URL.revokeObjectURL(url), 1000)
}

export function Indicadores() {
  // 90 días por defecto: la misma ventana que la pantalla pública Transparencia (ADR-23).
  const [periodo, setPeriodo] = useState<number>(90)
  const indicadores = useIndicadores(periodo)
  const datos = indicadores.data

  return (
    <>
      <Encabezado
        titulo="Indicadores"
        descripcion={datos ? `Del ${formatearDia(datos.desde)} al ${formatearDia(datos.hasta)}, en hora de Lima.` : undefined}
        acciones={
          <div className="flex flex-wrap items-center gap-3">
            <div role="group" aria-label="Periodo" className="flex rounded-campo border border-borde-campo bg-superficie p-0.5">
              {PERIODOS.map((p) => (
                <button
                  key={p}
                  type="button"
                  aria-pressed={periodo === p}
                  onClick={() => setPeriodo(p)}
                  className={cx(
                    'min-h-11 min-w-20 rounded-[6px] px-3 text-sm font-bold',
                    periodo === p ? 'tinte-verde text-verde' : 'text-tinta hover-tinta',
                  )}
                >
                  {p} días
                </button>
              ))}
            </div>
            <Boton icono={Download} disabled={!datos || indicadores.isError} onClick={() => datos && descargarCsv(datos)}>
              Descargar CSV
            </Boton>
          </div>
        }
      />
      {indicadores.isPending ? (
        <Cargando texto="Cargando indicadores…">
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
            {Array.from({ length: 4 }, (_, i) => (
              <Esqueleto key={i} className="h-32 rounded-tarjeta" />
            ))}
          </div>
          <div className="mt-5 grid grid-cols-2 gap-3 xl:grid-cols-4">
            {Array.from({ length: 4 }, (_, i) => (
              <Esqueleto key={i} className="h-24 rounded-tarjeta" />
            ))}
          </div>
          <Esqueleto className="mt-5 h-64 w-full rounded-tarjeta" />
        </Cargando>
      ) : indicadores.isError ? (
        <ErrorVista error={indicadores.error} alReintentar={() => void indicadores.refetch()} />
      ) : (
        <Contenido datos={indicadores.data} />
      )}
    </>
  )
}
