package pe.civika.shared.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** Las miniaturas se firman en lote y se reutilizan hasta poco antes de que venzan. */
class UrlsFirmadasTest {

    private var ahora = Instant.parse("2026-12-13T12:00:00Z")
    private val llamadas = mutableListOf<List<String>>()

    private fun cache(sinFirmar: Set<String> = emptySet()) = UrlsFirmadas(
        duracion = 10.minutes,
        margen = 1.minutes,
        ahora = { ahora },
        firmar = { rutas ->
            llamadas += rutas
            rutas.filterNot { it in sinFirmar }.associateWith { "https://firmada/$it?t=${ahora.epochSeconds}" }
        },
    )

    @Test
    fun firmaTodasLasRutasEnUnaSolaLlamada() = runTest {
        val urls = cache().urls(listOf("a.jpg", "b.jpg", "c.jpg"))

        assertEquals(listOf(listOf("a.jpg", "b.jpg", "c.jpg")), llamadas)
        assertEquals(setOf("a.jpg", "b.jpg", "c.jpg"), urls.keys)
    }

    @Test
    fun reutilizaLasFirmadasYSoloPideLasNuevas() = runTest {
        val cache = cache()
        val primera = cache.urls(listOf("a.jpg", "b.jpg"))

        ahora += 5.minutes
        val segunda = cache.urls(listOf("a.jpg", "b.jpg", "c.jpg"))

        assertEquals(listOf(listOf("a.jpg", "b.jpg"), listOf("c.jpg")), llamadas)
        assertEquals(primera["a.jpg"], segunda["a.jpg"])
    }

    @Test
    fun vuelveAFirmarLasQueEstanPorVencer() = runTest {
        val cache = cache()
        cache.urls(listOf("a.jpg"))

        // Vence a los 10 minutos; con el margen de 1 minuto ya no se reutiliza a los 9.
        ahora += 9.minutes + 1.seconds
        cache.urls(listOf("a.jpg"))

        assertEquals(listOf(listOf("a.jpg"), listOf("a.jpg")), llamadas)
    }

    @Test
    fun sinRutasNoLlamaAlServidor() = runTest {
        assertTrue(cache().urls(emptyList()).isEmpty())
        assertTrue(llamadas.isEmpty())
    }

    @Test
    fun noRepiteRutasEnLaLlamada() = runTest {
        cache().urls(listOf("a.jpg", "a.jpg", "b.jpg"))

        assertEquals(listOf(listOf("a.jpg", "b.jpg")), llamadas)
    }

    @Test
    fun siFallaDevuelveLasQueYaTeniaSinLanzar() = runTest {
        val conFallo = UrlsFirmadas(10.minutes, 1.minutes, { ahora }) { rutas ->
            llamadas += rutas
            if ("b.jpg" in rutas) error("sin red") else rutas.associateWith { "https://firmada/$it" }
        }
        conFallo.urls(listOf("a.jpg"))

        val urls = conFallo.urls(listOf("a.jpg", "b.jpg"))

        assertEquals(mapOf("a.jpg" to "https://firmada/a.jpg"), urls)
    }

    @Test
    fun unaRutaQueNoSePudoFirmarNoSeGuardaYSeReintentaLuego() = runTest {
        val cache = cache(sinFirmar = setOf("b.jpg"))

        val urls = cache.urls(listOf("a.jpg", "b.jpg"))
        cache.urls(listOf("a.jpg", "b.jpg"))

        assertEquals(setOf("a.jpg"), urls.keys)
        assertEquals(listOf(listOf("a.jpg", "b.jpg"), listOf("b.jpg")), llamadas)
    }

    @Test
    fun siElLoteFallaPorUnaRutaRotaLasDemasSeFirmanIgual() = runTest {
        // Storage responde con error por un objeto que no existe y el lote entero no se puede leer.
        val cache = UrlsFirmadas(10.minutes, 1.minutes, { ahora }) { rutas ->
            llamadas += rutas
            if ("rota.jpg" in rutas) error("signedURL nulo") else rutas.associateWith { "https://firmada/$it" }
        }

        val urls = cache.urls(listOf("a.jpg", "b.jpg", "rota.jpg", "c.jpg"))

        assertEquals(setOf("a.jpg", "b.jpg", "c.jpg"), urls.keys)
        // Primero el lote entero; luego mitades hasta aislar la rota: pocas llamadas, no una por ruta.
        assertEquals(listOf("a.jpg", "b.jpg", "rota.jpg", "c.jpg"), llamadas.first())
        assertTrue(llamadas.size <= 5)
    }

    @Test
    fun lasYaFirmadasNoEsperanAUnLoteEnCurso() = runTest {
        val bloqueo = CompletableDeferred<Unit>()
        val cache = UrlsFirmadas(10.minutes, 1.minutes, { ahora }) { rutas ->
            if ("lenta.jpg" in rutas) bloqueo.await()
            rutas.associateWith { "https://firmada/$it" }
        }
        cache.urls(listOf("a.jpg"))
        val lenta = async { cache.urls(listOf("lenta.jpg")) }
        runCurrent()

        // Mientras el lote lento sigue en vuelo, lo que ya está en memoria responde al instante.
        assertEquals(mapOf("a.jpg" to "https://firmada/a.jpg"), cache.urls(listOf("a.jpg")))

        bloqueo.complete(Unit)
        assertEquals(setOf("lenta.jpg"), lenta.await().keys)
    }
}
