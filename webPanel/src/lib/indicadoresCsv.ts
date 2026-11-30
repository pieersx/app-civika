// CSV de los indicadores del panel (RF-14). Usa las definiciones de las cuatro cifras de Transparencia (ADR-23):
// recibidos, resueltos, tiempo promedio en días y % dentro del plazo, para el total, cada categoría y cada zona. Las
// cifras son las que ve quien exporta (su entidad y el periodo elegido) y son exactas: no aplica la regla pública de
// «menos de 5», que es de Transparencia. Separador coma y punto decimal (es-PE), CRLF (RFC 4180) y BOM para que Excel
// lea las tildes; un Excel con separador de listas «;» (es-ES, es-AR) lo abrirá en una columna: se importa con
// «Datos > Desde texto/CSV» (la línea `sep=,` no se usa porque Excel ignora el BOM si va con ella).

import type { Indicadores } from './tipos'

const COLUMNAS = ['desde', 'hasta', 'grupo', 'nombre', 'recibidos', 'resueltos', 'tiempo_promedio_dias', 'pct_dentro_plazo']

type Celda = string | number | null | undefined

/** Las cifras de la RPC pueden llegar como texto; vacío si no hay valor o no es un número. */
function cifra(valor: Celda): string {
  if (valor === null || valor === undefined || String(valor).trim() === '') return ''
  const numero = Number(valor)
  return Number.isFinite(numero) ? String(numero) : ''
}

/**
 * Escapa un texto: entrecomilla si hace falta y evita que una hoja de cálculo lo tome por fórmula (OWASP, CSV
 * injection). El apóstrofo se verá en la celda: es el precio aceptado, y los nombres vienen del catálogo.
 */
function texto(valor: string): string {
  const seguro = /^[=+\-@\t\r]/.test(valor) ? `'${valor}` : valor
  return /[",\r\n]/.test(seguro) ? `"${seguro.replaceAll('"', '""')}"` : seguro
}

export function indicadoresACsv(datos: Indicadores): string {
  const fila = (grupo: string, nombre: string, recibidos: Celda, resueltos: Celda, tiempo: Celda, pct: Celda) =>
    [datos.desde, datos.hasta, grupo, texto(nombre), cifra(recibidos), cifra(resueltos), cifra(tiempo), cifra(pct)].join(',')

  const filas = [
    COLUMNAS.join(','),
    fila('Total', 'Todas', datos.total, datos.resueltos, datos.tiempo_promedio_dias, datos.pct_dentro_plazo),
    ...datos.por_categoria.map((c) =>
      fila('Categoría', c.categoria, c.total, c.resueltos, c.tiempo_promedio_dias, c.pct_dentro_plazo),
    ),
    ...datos.por_zona.map((z) => fila('Zona', z.zona, z.total, z.resueltos, z.tiempo_promedio_dias, z.pct_dentro_plazo)),
  ]
  return `\uFEFF${filas.join('\r\n')}\r\n`
}

export function nombreArchivoCsv(datos: Pick<Indicadores, 'desde' | 'hasta'>): string {
  return `indicadores-${datos.desde}-a-${datos.hasta}.csv`
}
