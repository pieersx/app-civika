package pe.civika.app.e2e

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.intercept.Interceptor
import coil3.request.ImageResult
import coil3.request.SuccessResult
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasTestTag
import org.junit.After
import org.junit.Test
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

    /** El cargador fijo de un test no debe quedar para los siguientes de la misma JVM. */
    @After
    fun restaurarCargadorDeImagenes() {
        SingletonImageLoader.reset()
    }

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
    fun conFotoLaTarjetaMuestraLaFotoYNoElIcono() {
        // Coil entrega una imagen ya hecha para cualquier URL: sin red, sin decodificar y sin los gráficos nativos de
        // Robolectric, que abortan la JVM en el CI de Linux.
        SingletonImageLoader.setUnsafe(
            ImageLoader.Builder(app).components { add(ImagenFija) }.build(),
        )
        val repo = RepoConPortadas(mundo.demo, fake = FakeIncidenteRepository(mundo.demo, firmarPortada = { "https://fotos.test/$it" }))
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

    /** Responde a cualquier petición con un color, como si la foto ya hubiera llegado. */
    private object ImagenFija : Interceptor {
        override suspend fun intercept(chain: Interceptor.Chain): ImageResult =
            SuccessResult(image = ColorDrawable(Color.GRAY).asImage(), request = chain.request, dataSource = DataSource.MEMORY)
    }

    private companion object {
        const val ESPERA_MS = 5_000L
    }
}
