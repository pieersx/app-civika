package pe.civika.app.e2e

import android.graphics.Bitmap
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasTestTag
import org.junit.Test
import org.robolectric.annotation.GraphicsMode
import pe.civika.app.R
import pe.civika.app.RepoConPortadas
import pe.civika.app.ui.components.TAG_MINIATURA_FOTO
import pe.civika.app.ui.components.tagMiniaturaCategoria
import pe.civika.shared.data.FakeIncidenteRepository
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Las tarjetas de las listas muestran la foto del problema o, si no tiene, el ícono grande de su categoría. */
class MiniaturasE2ETest : PruebaE2E() {

    @Test
    fun sinFotoLaTarjetaMuestraElIconoDeSuCategoria() {
        arrancarApp()
        tocar(texto(R.string.explorar_sin_cuenta))
        esperarTexto("Vereda sin rampa en el cruce")

        // Los datos de ejemplo no traen fotos: cada tarjeta de «Cerca de ti» muestra el ícono de su categoría.
        esperarSinFusionar(hasTestTag(tagMiniaturaCategoria("accesibilidad")))
        assertTrue(nodos(hasTestTag(TAG_MINIATURA_FOTO)).isEmpty())
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun conFotoLaTarjetaMuestraLaFotoYNoElIcono() {
        // Una foto de verdad en disco: Coil la decodifica sin red (con los gráficos nativos de Robolectric).
        val foto = File(app.cacheDir, "portada.png").apply {
            outputStream().use { Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        val url = "file:///" + foto.absolutePath.replace('\\', '/').trimStart('/')
        val repo = RepoConPortadas(mundo.demo, fake = FakeIncidenteRepository(mundo.demo, firmarPortada = { url }))
        mundo.incidentesDeLaApp = repo

        arrancarApp()
        tocar(texto(R.string.explorar_sin_cuenta))
        esperarTexto("Vereda sin rampa en el cruce")

        // La foto ya cargada en lugar del ícono, y todas las firmas en un solo lote.
        esperarSinFusionar(hasTestTag(TAG_MINIATURA_FOTO))
        assertTrue(nodos(hasTestTag(tagMiniaturaCategoria("accesibilidad"))).isEmpty())
        assertEquals(1, repo.lotes.size)
    }

    @Test
    fun siLaFotoNoSePuedeDescargarVuelveElIconoDeLaCategoria() {
        val rota = File(app.cacheDir, "no-existe.png")
        val url = "file:///" + rota.absolutePath.replace('\\', '/').trimStart('/')
        mundo.incidentesDeLaApp = RepoConPortadas(mundo.demo, fake = FakeIncidenteRepository(mundo.demo, firmarPortada = { url }))

        arrancarApp()
        tocar(texto(R.string.explorar_sin_cuenta))
        esperarTexto("Vereda sin rampa en el cruce")

        esperarSinFusionar(hasTestTag(tagMiniaturaCategoria("accesibilidad")))
        assertTrue(nodos(hasTestTag(TAG_MINIATURA_FOTO)).isEmpty())
    }

    /** La miniatura está dentro de la tarjeta, que se lee entera: se busca en el árbol sin fusionar. */
    private fun nodos(condicion: SemanticsMatcher) =
        compose.onAllNodes(condicion, useUnmergedTree = true).fetchSemanticsNodes()

    private fun esperarSinFusionar(condicion: SemanticsMatcher) {
        try {
            compose.waitUntil(ESPERA_MS) { nodos(condicion).isNotEmpty() }
        } catch (e: ComposeTimeoutException) {
            throw AssertionError("Tras $ESPERA_MS ms no apareció en pantalla: ${condicion.description}", e)
        }
    }

    private companion object {
        const val ESPERA_MS = 5_000L
    }
}
