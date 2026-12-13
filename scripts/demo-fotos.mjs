// Sube las fotos de la demo (supabase/demo/fotos/) al bucket privado `fotos`, en las rutas que usa supabase/demo.sql.
// El mapeo ruta → archivo vive en un solo lugar, supabase/demo/fotos/asignacion.json; antes de subir, el script
// comprueba que esas rutas son exactamente las de demo.sql, que cada archivo existe y está en catalogo.json y que
// ninguno se repite. Es idempotente (upsert): se puede volver a ejecutar. Al final verifica que cada ruta existe.
//
// Uso (desde la raíz del repo):
//   node scripts/demo-fotos.mjs            Supabase local (igual que --local): URL y clave de `supabase status`.
//   node scripts/demo-fotos.mjs --remoto   Proyecto enlazado (supabase/.temp/project-ref). Pide confirmación.
//
// La clave service_role se pide a la CLI en tiempo de ejecución y solo vive en memoria: no se escribe en ningún
// archivo. Cárgalo después de demo.sql (las rutas no dependen de la base, pero sin las filas de `fotos` nadie puede
// leerlas). Créditos de las fotos: supabase/demo/fotos/ATRIBUCIONES.md.

import { spawnSync } from 'node:child_process'
import { existsSync, readFileSync } from 'node:fs'
import { createInterface } from 'node:readline/promises'

const CARPETA = 'supabase/demo/fotos'
const BUCKET = 'fotos'

function destinoLocal() {
  const r = spawnSync('supabase status -o json', { encoding: 'utf8', shell: true })
  if (r.status !== 0) throw new Error('No pude leer `supabase status`. ¿Está corriendo `supabase start`?')
  const estado = JSON.parse(r.stdout)
  if (!estado.API_URL || !estado.SERVICE_ROLE_KEY) throw new Error('`supabase status` no devolvió la URL o la clave.')
  return { url: estado.API_URL, clave: estado.SERVICE_ROLE_KEY }
}

function claveServicio(ref) {
  // Una sola cadena (el ref es alfanumérico): en Windows la CLI se resuelve por el shell sin el aviso DEP0190.
  if (!/^[a-z0-9]+$/.test(ref)) throw new Error('El project-ref enlazado no es válido.')
  const r = spawnSync(`supabase projects api-keys --project-ref ${ref} -o json`, { encoding: 'utf8', shell: true })
  if (r.status !== 0) throw new Error('La CLI de Supabase no devolvió las claves. ¿Hiciste supabase login?')
  const claves = JSON.parse(r.stdout)
  const servicio = claves.find((k) => k.name === 'service_role')
  if (!servicio) throw new Error('No encontré la clave service_role del proyecto.')
  return servicio.api_key
}

function leerAsignacion() {
  const asignacion = JSON.parse(readFileSync(`${CARPETA}/asignacion.json`, 'utf8'))
  const catalogo = new Set(JSON.parse(readFileSync(`${CARPETA}/catalogo.json`, 'utf8')).map((f) => f.archivo))
  const errores = []
  const rutas = new Set()
  const archivos = new Set()
  for (const { storage_path: ruta, archivo } of asignacion) {
    if (!/^[0-9a-f-]{36}\/demo-\d{3}-\d\.jpg$/.test(ruta ?? '')) errores.push(`Ruta con formato inesperado: ${ruta}`)
    if (rutas.has(ruta)) errores.push(`Ruta repetida: ${ruta}`)
    if (archivos.has(archivo)) errores.push(`Archivo repetido: ${archivo}`)
    if (!catalogo.has(archivo)) errores.push(`Archivo que no está en catalogo.json: ${archivo}`)
    if (!existsSync(`${CARPETA}/${archivo}`)) errores.push(`No existe ${CARPETA}/${archivo}`)
    rutas.add(ruta)
    archivos.add(archivo)
  }
  // demo.sql y asignacion.json deben nombrar exactamente las mismas rutas.
  const enSql = new Set(readFileSync('supabase/demo.sql', 'utf8').match(/[0-9a-f-]{36}\/demo-\d{3}-\d\.jpg/g) ?? [])
  for (const ruta of enSql) if (!rutas.has(ruta)) errores.push(`demo.sql usa ${ruta}, que no está en asignacion.json`)
  for (const ruta of rutas) if (!enSql.has(ruta)) errores.push(`asignacion.json tiene ${ruta}, que no está en demo.sql`)
  if (errores.length) throw new Error(`asignacion.json no es válido:\n  ${errores.join('\n  ')}`)
  return asignacion
}

async function storage(url, clave, ruta, opciones = {}) {
  return fetch(`${url}/storage/v1${ruta}`, {
    ...opciones,
    headers: { apikey: clave, Authorization: `Bearer ${clave}`, ...opciones.headers },
  })
}

async function confirmar(texto) {
  const rl = createInterface({ input: process.stdin, output: process.stdout })
  try {
    return (await rl.question(texto)).trim().toLowerCase() === 'si'
  } finally {
    rl.close()
  }
}

const argumentos = process.argv.slice(2)
const desconocidos = argumentos.filter((a) => a !== '--local' && a !== '--remoto')
if (desconocidos.length || (argumentos.includes('--local') && argumentos.includes('--remoto'))) {
  console.error('Uso: node scripts/demo-fotos.mjs [--local | --remoto]')
  process.exit(2)
}
const remoto = argumentos.includes('--remoto')
const asignacion = leerAsignacion()

let url
let clave
if (remoto) {
  const ref = readFileSync('supabase/.temp/project-ref', 'utf8').trim()
  url = `https://${ref}.supabase.co`
  console.log(`Destino REMOTO: ${url} (bucket ${BUCKET}, ${asignacion.length} fotos).`)
  if (!(await confirmar('Escribe «si» para subir las fotos a este proyecto: '))) {
    console.log('Cancelado: no se subió nada.')
    process.exit(1)
  }
  clave = claveServicio(ref)
} else {
  ;({ url, clave } = destinoLocal())
  console.log(`Destino local: ${url} (bucket ${BUCKET}, ${asignacion.length} fotos).`)
}

for (const { storage_path: ruta, archivo } of asignacion) {
  const respuesta = await storage(url, clave, `/object/${BUCKET}/${ruta}`, {
    method: 'POST',
    headers: { 'Content-Type': 'image/jpeg', 'x-upsert': 'true', 'Cache-Control': 'max-age=3600' },
    body: readFileSync(`${CARPETA}/${archivo}`),
  })
  if (!respuesta.ok) throw new Error(`Subida de ${ruta}: HTTP ${respuesta.status} ${await respuesta.text()}`)
  console.log(`Subida: ${ruta} ← ${archivo}`)
}

// Verificación: cada ruta existe en el bucket y es un JPEG.
const faltan = []
for (const { storage_path: ruta } of asignacion) {
  const respuesta = await storage(url, clave, `/object/info/${BUCKET}/${ruta}`)
  const info = respuesta.ok ? await respuesta.json() : null
  const tipo = info?.content_type ?? info?.metadata?.mimetype
  if (tipo !== 'image/jpeg') faltan.push(`${ruta} (HTTP ${respuesta.status}, ${tipo ?? 'sin tipo'})`)
}
if (faltan.length) {
  console.error(`No se verificaron ${faltan.length} rutas:\n  ${faltan.join('\n  ')}`)
  process.exit(1)
}
const incidentes = new Set(asignacion.map((a) => a.storage_path.match(/demo-(\d{3})-/)[1]))
console.log(`Listo: ${asignacion.length} fotos verificadas en ${url}, de ${incidentes.size} incidentes demo.`)
