package pe.civika.shared.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * URL firmadas de las fotos (ADR-19), guardadas en memoria por ruta hasta [margen] antes de que venzan. Pide en una sola
 * llamada a [firmar] todas las rutas que no tiene (o que están por vencer), así una lista de tarjetas cuesta una
 * petición y volver a ella no cuesta ninguna. Nunca lanza: lo que no se pudo firmar simplemente no aparece y se vuelve a
 * pedir la próxima vez.
 */
internal class UrlsFirmadas(
    private val duracion: Duration,
    private val margen: Duration,
    private val ahora: () -> Instant = { Clock.System.now() },
    /** Firma un lote de rutas; devuelve las que pudo, por ruta. Si el lote entero falla, lanza. */
    private val firmar: suspend (List<String>) -> Map<String, String>,
) {
    private class Firmada(val url: String, val reutilizableHasta: Instant)

    // El candado solo protege el mapa: la firma (la red) va fuera, para que un lote lento no haga esperar a las rutas
    // que ya están en memoria. Dos pantallas que piden a la vez la misma ruta nueva pueden firmarla dos veces: es raro
    // y no hace daño.
    private val mutex = Mutex()
    private val porRuta = mutableMapOf<String, Firmada>()

    /** Las URL de las [rutas] que se pudieron firmar, por ruta. */
    suspend fun urls(rutas: Collection<String>): Map<String, String> {
        val pedidas = rutas.filter { it.isNotBlank() }.distinct()
        if (pedidas.isEmpty()) return emptyMap()
        val faltan = mutex.withLock {
            val momento = ahora()
            pedidas.filter { ruta -> porRuta[ruta]?.let { it.reutilizableHasta <= momento } ?: true }
        }
        if (faltan.isNotEmpty()) {
            val firmadoEn = ahora()
            val nuevas = firmarPorPartes(faltan)
            val hasta = firmadoEn + duracion - margen
            mutex.withLock { nuevas.forEach { (ruta, url) -> porRuta[ruta] = Firmada(url, hasta) } }
        }
        return mutex.withLock {
            val momento = ahora()
            pedidas.mapNotNull { ruta -> porRuta[ruta]?.takeIf { it.reutilizableHasta > momento }?.let { ruta to it.url } }
                .toMap()
        }
    }

    /**
     * Una sola llamada para todo el lote. Si falla (p. ej. Storage responde con error por un objeto que no existe y el
     * lote no se puede leer), se parte en mitades hasta aislar las rutas rotas: las demás se firman igual.
     */
    private suspend fun firmarPorPartes(rutas: List<String>): Map<String, String> {
        val firmadas = try {
            firmar(rutas)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            null
        }
        if (firmadas != null) {
            val pedidas = rutas.toSet()
            return firmadas.filter { (ruta, url) -> ruta in pedidas && url.isNotBlank() }
        }
        if (rutas.size == 1) return emptyMap()
        val mitad = rutas.size / 2
        return firmarPorPartes(rutas.subList(0, mitad)) + firmarPorPartes(rutas.subList(mitad, rutas.size))
    }
}
