import { CircleAlert, CircleCheck, LogIn } from 'lucide-react'
import { useEffect } from 'react'
import { MarcoAcceso } from './MarcoAcceso'

/**
 * Destino del enlace de confirmación que recibe quien se registra en la app. El panel no abre sesión con él:
 * la cuenta ya quedó confirmada en Supabase y el ciudadano entra desde la app.
 */
export function CorreoConfirmado({ caducado }: { caducado: boolean }) {
  const titulo = caducado ? 'Confirmación de correo' : 'Correo confirmado'
  const Icono = caducado ? CircleAlert : CircleCheck
  useTituloDocumento(titulo)

  return (
    <MarcoAcceso titulo={titulo} enfocarTitulo>
      <p className="flex items-start gap-3 text-base text-tinta">
        <Icono aria-hidden="true" className={caducado ? 'mt-0.5 size-6 shrink-0 text-tinta-suave' : 'mt-0.5 size-6 shrink-0 text-verde'} />
        <span>
          {caducado
            ? 'Este enlace ya se usó o caducó. Si ya confirmaste, inicia sesión en la app.'
            : 'Ya puedes iniciar sesión en la app Cívika.'}
        </span>
      </p>
    </MarcoAcceso>
  )
}

/**
 * Enlace de Auth que falló en la raíz sin decir su tipo: puede ser de registro (ciudadano) o de recuperación
 * (de la app o del personal). El mensaje sirve para ambos y el personal tiene a mano el inicio de sesión.
 */
export function EnlaceCaducado() {
  const titulo = 'Enlace no válido'
  useTituloDocumento(titulo)

  return (
    <MarcoAcceso titulo={titulo} enfocarTitulo>
      <div className="flex flex-col gap-6">
        <p className="flex items-start gap-3 text-base text-tinta">
          <CircleAlert aria-hidden="true" className="mt-0.5 size-6 shrink-0 text-tinta-suave" />
          <span>
            Este enlace ya se usó o caducó. Si confirmabas tu correo, inicia sesión en la app; si era para cambiar tu
            contraseña, pide uno nuevo.
          </span>
        </p>
        <a
          href="/"
          className="inline-flex min-h-12 items-center justify-center gap-2 rounded-campo px-4 text-sm font-bold text-terracota-texto hover-tinta"
        >
          <LogIn aria-hidden="true" className="size-5 shrink-0" />
          Ir al inicio de sesión del panel
        </a>
      </div>
    </MarcoAcceso>
  )
}

function useTituloDocumento(titulo: string) {
  useEffect(() => {
    const anterior = document.title
    document.title = `${titulo} · Cívika`
    return () => {
      document.title = anterior
    }
  }, [titulo])
}
