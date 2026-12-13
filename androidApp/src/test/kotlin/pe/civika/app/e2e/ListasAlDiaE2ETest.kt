package pe.civika.app.e2e

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import org.junit.Test
import pe.civika.app.R
import kotlin.test.assertTrue

/**
 * Las pestañas conservan su estado al cambiar de una a otra: lo reportado tiene que aparecer en el Mapa y en Inicio
 * sin reiniciar la app (antes el Mapa se quedaba con la lista de cuando se abrió por primera vez).
 */
class ListasAlDiaE2ETest : PruebaE2E() {

    @Test
    fun loReportadoApareceEnElMapaYEnInicioSinReiniciarLaApp() {
        mundo.iniciarSesion()
        arrancarApp()
        esperarTexto("Bache profundo en la pista")

        // El Mapa se abre antes de reportar, en su vista en lista y filtrado por la categoría del reporte.
        tocar(texto(R.string.nav_mapa))
        tocar(texto(R.string.mapa_ver_lista))
        // El chip de la categoría (las tarjetas de la lista también dicen «Residuos»).
        compose.onNode(hasText(CATEGORIA) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox)).performClick()
        compose.waitForIdle()
        assertTrue(compose.onAllNodes(hasText(DESCRIPCION)).fetchSemanticsNodes().isEmpty())

        // Se reporta desde Inicio.
        tocar(texto(R.string.nav_inicio))
        abrirReporte()
        completarReporte(CATEGORIA, DESCRIPCION)
        esperarTexto(texto(R.string.detalle_es_tuyo))
        tocar(texto(R.string.volver))

        // Inicio ya lo muestra en «Cerca de ti» y en «Tu reporte en curso».
        esperarTexto(DESCRIPCION)

        // De vuelta en el Mapa: sigue en lista, con el filtro, y el reporte nuevo está.
        tocar(texto(R.string.nav_mapa))
        esperarTexto(texto(R.string.mapa_ver_mapa))
        esperarTexto(DESCRIPCION)
    }

    private companion object {
        const val CATEGORIA = "Residuos"
        const val DESCRIPCION = "Bolsas de basura rotas junto a la puerta 3"
    }
}
