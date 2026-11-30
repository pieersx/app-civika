package pe.civika.shared

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull

class SinFallarTest {

    @Test
    fun devuelveElResultadoSiNoFalla() = runTest {
        assertEquals(3, sinFallar { 1 + 2 })
    }

    @Test
    fun siFallaDevuelveNull() = runTest {
        assertNull(sinFallar<Int> { throw IllegalStateException("falló") })
    }

    @Test
    fun laCancelacionNoSeTragaParaQueLaCorrutinaSePuedaCancelar() = runTest {
        assertFailsWith<CancellationException> { sinFallar { throw CancellationException("cancelada") } }
    }

    @Test
    fun unaCorrutinaCanceladaNoSigueAunqueElErrorNoSeaDeCancelacion() = runTest {
        var siguio = false
        val trabajo = launch {
            // Como una llamada HTTP que, al cancelarla, falla con su propia excepción.
            sinFallar<Unit> {
                currentCoroutineContext().cancel()
                throw IllegalStateException("la conexión se cerró")
            }
            siguio = true
        }

        trabajo.join()

        assertFalse(siguio)
    }
}
