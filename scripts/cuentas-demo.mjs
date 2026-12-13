// Crea (o pone al día) las cuentas fijas de la demo en el proyecto Supabase enlazado: ciudadano, entidad y
// moderación (#50), dos vecinos más para apoyar o comentar en la demo y el personal de la Municipalidad de Lima, Pluz
// Energía y Sedapal. Las contraseñas se generan aquí con
// `crypto`, se guardan solo en `.env.e2e` (ignorado por git) y nunca se imprimen. Es idempotente: si el archivo de
// salida ya tiene una contraseña, la reutiliza y la vuelve a fijar.
//
// Uso (desde la raíz del repo, con la CLI de Supabase con sesión iniciada y el proyecto enlazado):
//   node scripts/cuentas-demo.mjs
//   node scripts/cuentas-demo.mjs --local --salida <ruta>
// Con `--local` usa el Supabase local (URL y clave de `supabase status`) y exige `--salida`, un archivo distinto de
// `.env.e2e`, para no pisar las contraseñas del proyecto remoto. `--salida` solo vale con `--local`: en remoto las
// contraseñas siempre se leen y se guardan en `.env.e2e`, para no fijar en las cuentas unas que nadie conserva.
//
// La clave service_role se pide a la CLI en tiempo de ejecución y solo vive en memoria: no se escribe en ningún
// archivo. Los roles (entidad y moderador) se asignan después con `supabase/roles-demo.sql`; ver docs/despliegue.md §1.

import { spawnSync } from 'node:child_process'
import { randomBytes } from 'node:crypto'
import { existsSync, readFileSync, writeFileSync } from 'node:fs'
import { resolve } from 'node:path'

const ARCHIVO_REMOTO = '.env.e2e'
const VERSION_POLITICA = '2026-10' // Validaciones.VERSION_POLITICA

const CUENTAS = [
  { clave: 'CIUDADANO', correo: 'ciudadano.demo@civika.test', nombre: 'Ana (demo)' },
  { clave: 'ENTIDAD', correo: 'unmsm.demo@civika.test', nombre: 'Personal UNMSM (demo)' },
  { clave: 'MODERADOR', correo: 'moderacion.demo@civika.test', nombre: 'Moderación (demo)' },
  { clave: 'VECINO1', correo: 'vecino1.demo@civika.test', nombre: 'Vecino demo 1' },
  { clave: 'VECINO2', correo: 'vecino2.demo@civika.test', nombre: 'Vecino demo 2' },
  // Personal de las otras entidades del piloto (ADR-12): cada una ve en el panel solo lo suyo.
  { clave: 'MUNICIPALIDAD', correo: 'municipalidad.demo@civika.test', nombre: 'Municipalidad de Lima (demo)' },
  { clave: 'PLUZ', correo: 'pluz.demo@civika.test', nombre: 'Pluz Energía (demo)' },
  { clave: 'SEDAPAL', correo: 'sedapal.demo@civika.test', nombre: 'Sedapal (demo)' },
]

function leerArgumentos(argumentos) {
  const uso = 'Uso: node scripts/cuentas-demo.mjs [--local --salida <ruta>]'
  let local = false
  let salida = null
  for (let i = 0; i < argumentos.length; i++) {
    const siguiente = argumentos[i + 1]
    if (argumentos[i] === '--local') local = true
    else if (argumentos[i] === '--salida' && siguiente && !siguiente.startsWith('--')) salida = argumentos[++i]
    else throw new Error(uso)
  }
  if (!local && salida) throw new Error(`--salida solo vale con --local.\n${uso}`)
  if (local && (!salida || resolve(salida) === resolve(ARCHIVO_REMOTO))) {
    throw new Error(`Con --local hace falta --salida <ruta>, distinta de ${ARCHIVO_REMOTO}.\n${uso}`)
  }
  return { local, archivo: salida ?? ARCHIVO_REMOTO }
}

function leerEnv(archivo) {
  if (!existsSync(archivo)) return {}
  const valores = {}
  for (const linea of readFileSync(archivo, 'utf8').split(/\r?\n/)) {
    const m = linea.match(/^([A-Z0-9_]+)=(.*)$/)
    if (m) valores[m[1]] = m[2]
  }
  return valores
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

function destinoLocal() {
  const r = spawnSync('supabase status -o json', { encoding: 'utf8', shell: true })
  if (r.status !== 0) throw new Error('No pude leer `supabase status`. ¿Está corriendo `supabase start`?')
  const estado = JSON.parse(r.stdout)
  if (!estado.API_URL || !estado.SERVICE_ROLE_KEY) throw new Error('`supabase status` no devolvió la URL o la clave.')
  return { url: estado.API_URL, clave: estado.SERVICE_ROLE_KEY }
}

function destinoRemoto() {
  const ref = readFileSync('supabase/.temp/project-ref', 'utf8').trim()
  return { url: `https://${ref}.supabase.co`, clave: claveServicio(ref) }
}

async function admin(url, clave, ruta, opciones = {}) {
  const respuesta = await fetch(`${url}/auth/v1/admin${ruta}`, {
    ...opciones,
    headers: { apikey: clave, Authorization: `Bearer ${clave}`, 'Content-Type': 'application/json' },
  })
  if (!respuesta.ok) throw new Error(`Auth admin ${ruta}: HTTP ${respuesta.status} ${await respuesta.text()}`)
  return respuesta.json()
}

const { local, archivo: ARCHIVO } = leerArgumentos(process.argv.slice(2))
const { url, clave } = local ? destinoLocal() : destinoRemoto()
const env = leerEnv(ARCHIVO)
const { users: existentes } = await admin(url, clave, '/users?per_page=1000')

const salida = [
  '# Cuentas fijas de la demo (generado por scripts/cuentas-demo.mjs). NO se commitea.',
  `E2E_SUPABASE_URL=${url}`,
]
for (const cuenta of CUENTAS) {
  const contrasena = env[`E2E_${cuenta.clave}_PASSWORD`] || randomBytes(18).toString('base64url')
  const previo = existentes.find((u) => u.email === cuenta.correo)
  if (previo) {
    await admin(url, clave, `/users/${previo.id}`, { method: 'PUT', body: JSON.stringify({ password: contrasena }) })
  } else {
    await admin(url, clave, '/users', {
      method: 'POST',
      body: JSON.stringify({
        email: cuenta.correo,
        password: contrasena,
        email_confirm: true,
        user_metadata: { nombre: cuenta.nombre, version_politica: VERSION_POLITICA },
      }),
    })
  }
  salida.push(`E2E_${cuenta.clave}_EMAIL=${cuenta.correo}`, `E2E_${cuenta.clave}_PASSWORD=${contrasena}`)
  console.log(`${previo ? 'Actualizada' : 'Creada'}: ${cuenta.correo} (contraseña en ${ARCHIVO})`)
}
writeFileSync(ARCHIVO, salida.join('\n') + '\n', { mode: 0o600 })
console.log(`Listo. Las contraseñas están en ${ARCHIVO}${local ? '' : ', que git ignora'}.`)
