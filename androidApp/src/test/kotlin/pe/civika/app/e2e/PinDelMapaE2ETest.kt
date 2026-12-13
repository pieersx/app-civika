package pe.civika.app.e2e

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import pe.civika.app.R
import pe.civika.app.feature.reporte.TAG_MAPA_LUGAR

/**
 * Paso 2 del reporte: el mapa con el pin fijo va dentro de un paso desplazable. Arrastrar sobre el mapa tiene que
 * mover el mapa, no desplazar el paso (antes el desplazamiento del paso se quedaba con el gesto y el pin no se podía
 * llevar a su sitio); fuera del mapa, el paso se sigue desplazando hasta la descripción y «Continuar».
 */
@Config(qualifiers = "w411dp-h480dp-xxhdpi")
class PinDelMapaE2ETest : PruebaE2E() {

    @Test
    fun arrastrarSobreElMapaNoDesplazaElPasoPeroFueraDelMapaSi() {
        mundo.iniciarSesion()
        arrancarApp()
        abrirReporte()
        elegirFotoDeGaleria()
        esperar(hasContentDescription(texto(R.string.foto_cd, 1)))
        tocar("Residuos")
        tocar(texto(R.string.continuar))
        esperarTexto(texto(R.string.ubicacion_dentro))

        val inicio = arribaDelTitulo()
        // Como un dedo de verdad: el toque llega en un cuadro y el arrastre en los siguientes (la prueba manda juntos
        // los eventos de un mismo bloque, sin cuadros entre ellos).
        val mapa = compose.onNode(hasTestTag(TAG_MAPA_LUGAR))
        mapa.performTouchInput { down(center) }
        compose.waitForIdle()
        mapa.performTouchInput {
            repeat(10) { moveBy(Offset(0f, -40f)) }
            up()
        }
        compose.waitForIdle()
        assertEquals(inicio, arribaDelTitulo(), "Arrastrar sobre el mapa desplazó el paso")

        compose.onNode(hasText(texto(R.string.ubicacion_texto))).performTouchInput { swipeUp(startY = bottom, endY = bottom - 600f) }
        compose.waitForIdle()
        assertTrue(arribaDelTitulo() < inicio, "Fuera del mapa, el paso tiene que seguir desplazándose")
    }

    private fun arribaDelTitulo() = compose.onNode(hasText(texto(R.string.ubicacion_titulo))).getUnclippedBoundsInRoot().top
}
