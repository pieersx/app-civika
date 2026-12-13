package pe.civika.app.e2e

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import org.junit.Test
import pe.civika.app.R
import pe.civika.shared.domain.EtiquetaImagen
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Sugerencia de categoría (ADR-13): la foto propone una categoría en el celular y el ciudadano decide, en el paso 1. */
class SugerenciaE2ETest : PruebaE2E() {

    @Test
    fun laFotoSugiereUnaCategoriaYTocarElChipLaElige() {
        mundo.clasificador.etiquetas = listOf(EtiquetaImagen("Sky", 0.97f), EtiquetaImagen("Junk", 0.82f))
        mundo.iniciarSesion()
        arrancarApp()

        abrirReporte()
        elegirFotoDeGaleria()
        esperar(hasContentDescription(texto(R.string.foto_cd, 1)))

        // Propone «Residuos» con su confianza, pero no la elige por su cuenta.
        val chip = texto(R.string.sugerencia_chip, "Residuos", 82)
        esperarTexto(chip)
        assertTrue(compose.onAllNodes(hasText("Residuos") and isSelected()).fetchSemanticsNodes().isEmpty())

        tocar(chip)
        esperar(hasText("Residuos") and isSelected())

        // Se clasificó la copia guardada en el celular (no el original de la galería), una sola vez.
        assertEquals(listOf(mundo.fotos.guardadas.single()), mundo.clasificador.clasificadas)

        tocar(texto(R.string.continuar))
        esperarTexto(texto(R.string.ubicacion_dentro))
        escribir(texto(R.string.descripcion), "Bolsas de basura rotas junto a la puerta 3")
        tocar(texto(R.string.continuar))
        tocar(texto(R.string.revisar_enviar))
        esperarTexto("Enviado · CVK-000132", parcial = true)
    }

    @Test
    fun siNadaEncajaNoSePropone() {
        mundo.clasificador.etiquetas = listOf(EtiquetaImagen("Cat", 0.99f))
        mundo.iniciarSesion()
        arrancarApp()

        abrirReporte()
        elegirFotoDeGaleria()
        esperar(hasContentDescription(texto(R.string.foto_cd, 1)))

        esperarTexto("Residuos")
        compose.waitForIdle()
        assertTrue(compose.onAllNodes(hasText("Sugerencia:", substring = true)).fetchSemanticsNodes().isEmpty())
    }
}
