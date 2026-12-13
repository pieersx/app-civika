// Crea (o pone al día) las 3 cuentas fijas de la demo en el proyecto Supabase enlazado: ciudadano, entidad y
// moderación (#50). Las contraseñas se generan aquí con `crypto`, se guardan solo en `.env.e2e` (ignorado por git)
// y nunca se imprimen. Es idempotente: si `.env.e2e` ya tiene una contraseña, la reutiliza y la vuelve a fijar.
//
// Uso (desde la raíz del repo, con la CLI de Supabase con sesión iniciada y el proyecto enlazado):
//   node scripts/cuentas-demo.mjs
//
// La clave service_role se pide a la CLI en tiempo de ejecución y solo vive en memoria: no se escribe en ningún
// archivo. Los roles (entidad y moderador) se asignan después con SQL; ver docs/despliegue.md §2.

import { spawnSync } from 'node:child_process'
import { randomBytes } from 'node:crypto'
import { existsSync, readFileSync, writeFileSync } from 'node:fs'

const ARCHIVO = '.env.e2e'
const VERSION_POLITICA = '2026-10' // Validaciones.VERSION_POLITICA

const CUENTAS = [
  { clave: 'CIUDADANO', correo: 'ciudadano.demo@civika.test', nombre: 'Ana (demo)' },
  { clave: 'ENTIDAD', correo: 'unmsm.demo@civika.test', nombre: 'Personal UNMSM (demo)' },
  { clave: 'MODERADOR', correo: 'moderacion.demo@civika.test', nombre: 'Moderación (demo)' },
]

function leerEnv() {
  if (!existsSync(ARCHIVO)) return {}
  const valores = {}
  for (const linea of readFileSync(ARCHIVO, 'utf8').split(/\r?\n/)) {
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

async function admin(url, clave, ruta, opciones = {}) {
  const respuesta = await fetch(`${url}/auth/v1/admin${ruta}`, {
    ...opciones,
    headers: { apikey: clave, Authorization: `Bearer ${clave}`, 'Content-Type': 'application/json' },
  })
  if (!respuesta.ok) throw new Error(`Auth admin ${ruta}: HTTP ${respuesta.status} ${await respuesta.text()}`)
  return respuesta.json()
}

const ref = readFileSync('supabase/.temp/project-ref', 'utf8').trim()
const url = `https://${ref}.supabase.co`
const clave = claveServicio(ref)
const env = leerEnv()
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
console.log(`Listo. Las contraseñas están en ${ARCHIVO}, que git ignora.`)
