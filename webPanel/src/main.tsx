import '@fontsource/bricolage-grotesque/600.css'
import '@fontsource/bricolage-grotesque/700.css'
import '@fontsource/atkinson-hyperlegible-next/400.css'
import '@fontsource/atkinson-hyperlegible-next/700.css'
import './styles/index.css'
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { App } from './App'
import { aplicarTema } from './lib/tema'
import { leerRetornoAuth, RUTA_CONFIRMADO } from './sesion/retornoAuth'

aplicarTema()

// Se lee antes de crear el cliente de Supabase. Con la confirmación de registro se quitan el token o el error de
// la URL: así supabase-js no abre la sesión del ciudadano y recargar la página no vuelve a procesar el enlace.
const retornoAuth = leerRetornoAuth(window.location.href)
if (retornoAuth?.tipo === 'confirmacion') window.history.replaceState(null, '', RUTA_CONFIRMADO)

const raiz = document.getElementById('root')
if (!raiz) throw new Error('Falta #root en index.html')
createRoot(raiz).render(
  <StrictMode>
    <App retornoAuth={retornoAuth} />
  </StrictMode>,
)
