package pe.civika.shared

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Para lo que es un extra (la copia sin conexión, la sugerencia, el widget…): devuelve lo que da [bloque] o `null` si
 * falla, y el flujo sigue. La cancelación sí se relanza, para no dejar viva una corrutina que se pidió cancelar, también
 * cuando lo cancelado falla con otra excepción (una llamada HTTP cortada, por ejemplo).
 */
suspend fun <T> sinFallar(bloque: suspend () -> T): T? = try {
    bloque()
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    currentCoroutineContext().ensureActive()
    null
}
