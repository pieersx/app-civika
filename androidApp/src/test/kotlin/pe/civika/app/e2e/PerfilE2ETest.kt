package pe.civika.app.e2e

import org.junit.Test
import pe.civika.app.R

/** Perfil enlaza a Permisos de la app y a los indicadores públicos, también sin cuenta (tablero `Perfil`). */
class PerfilE2ETest : PruebaE2E() {

    @Test
    fun desdePerfilSeLeeQuePermisosPideLaAppYSeVuelveConEntendido() {
        arrancarApp()
        tocar(texto(R.string.explorar_sin_cuenta))
        tocar(texto(R.string.nav_perfil))

        tocar(texto(R.string.permisos_enlace))
        esperarTexto(texto(R.string.permisos_titulo))
        esperarTexto(texto(R.string.permisos_ubicacion_cuando))

        tocar(texto(R.string.permisos_entendido))
        esperarQueDesaparezca(texto(R.string.permisos_titulo))
        esperarTexto(texto(R.string.permisos_enlace))
    }

    @Test
    fun desdePerfilSeAbrenLosIndicadoresPublicos() {
        arrancarApp()
        tocar(texto(R.string.explorar_sin_cuenta))
        tocar(texto(R.string.nav_perfil))

        tocar(texto(R.string.perfil_indicadores))

        esperarTexto(texto(R.string.transparencia_encabezado))
    }
}
