package pe.civika.app.e2e

import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import org.junit.Test
import pe.civika.app.feature.perfil.MARCA_TEMA
import pe.civika.app.R
import kotlin.test.assertTrue

/**
 * Perfil sin cuenta: enlaza a Permisos de la app (se vuelve con la flecha) y ofrece un único «Iniciar sesión».
 * Notificaciones y Transparencia ya no tienen entrada desde Perfil: su única entrada está en Inicio.
 */
class PerfilE2ETest : PruebaE2E() {

    @Test
    fun desdePerfilSeLeeQuePermisosPideLaAppYSeVuelveConLaFlecha() {
        arrancarApp()
        tocar(texto(R.string.explorar_sin_cuenta))
        tocar(texto(R.string.nav_perfil))

        tocar(texto(R.string.permisos_enlace))
        esperarTexto(texto(R.string.permisos_ubicacion))
        esperarTexto(texto(R.string.permisos_rechazar))

        tocar(texto(R.string.permisos_volver))
        esperarQueDesaparezca(texto(R.string.permisos_ubicacion))
        esperarTexto(texto(R.string.permisos_enlace))
    }

    @Test
    fun sinCuentaPerfilMuestraUnaLineaYUnSoloIniciarSesion() {
        arrancarApp()
        tocar(texto(R.string.explorar_sin_cuenta))
        tocar(texto(R.string.nav_perfil))

        esperarTexto(texto(R.string.perfil_sin_sesion))
        esperarQueDesaparezca(texto(R.string.inicio_saludo_anonimo))
        assertTrue(compose.onAllNodes(hasText(texto(R.string.iniciar_sesion))).fetchSemanticsNodes().size == 1)
        assertTrue(compose.onAllNodes(hasText(texto(R.string.crear_cuenta))).fetchSemanticsNodes().isEmpty())
        assertTrue(compose.onAllNodes(hasText(texto(R.string.transparencia_titulo))).fetchSemanticsNodes().isEmpty())
        assertTrue(compose.onAllNodes(hasText(texto(R.string.notificaciones_titulo))).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun elTemaSeEligeConIconoYNombreYLaOpcionVigenteLlevaMarca() {
        arrancarApp()
        tocar(texto(R.string.explorar_sin_cuenta))
        tocar(texto(R.string.nav_perfil))

        val sistema = compose.onNode(hasText(texto(R.string.tema_sistema)) and isSelectable())
        val oscuro = compose.onNode(hasText(texto(R.string.tema_oscuro)) and isSelectable())
        sistema.assertIsSelected()
        oscuro.assertIsNotSelected()
        assertTrue(compose.onAllNodes(hasTestTag(MARCA_TEMA), useUnmergedTree = true).fetchSemanticsNodes().size == 1)

        tocar(texto(R.string.tema_oscuro))
        compose.waitForIdle()
        oscuro.assertIsSelected()
        sistema.assertIsNotSelected()
        assertTrue(compose.onAllNodes(hasTestTag(MARCA_TEMA), useUnmergedTree = true).fetchSemanticsNodes().size == 1)
    }
}
