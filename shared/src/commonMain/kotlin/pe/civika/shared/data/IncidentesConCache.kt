package pe.civika.shared.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import pe.civika.shared.domain.Categoria
import pe.civika.shared.domain.ErrorCivika
import pe.civika.shared.domain.ListaPublica
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * Envuelve al repositorio real para que la app siga siendo útil sin señal (RNF-11, ADR-24). Lo que llega de la red
 * reemplaza la copia de [cache]; si la red falla, se devuelve la copia (con su fecha) y, si no hay copia, el error.
 * Solo pasan por aquí los datos públicos: la lista (por [listarConOrigen], que dice de cuándo es y trae las categorías)
 * y las categorías.
 * Todo lo demás, también `listar()`, va directo al repositorio real: nada devuelve una copia sin decirlo.
 */
class IncidentesConCache(
    private val real: IncidenteRepository,
    private val cache: CacheIncidentes,
    private val ahora: () -> Instant = { Clock.System.now() },
) : IncidenteRepository by real {

    override suspend fun listarConOrigen(): ListaPublica = coroutineScope {
        // Las categorías se actualizan a la par, para que un reporte sin señal tenga su paso 3 aunque el ciudadano
        // nunca haya abierto el formulario con señal, y viajan con la lista (el mapa no las vuelve a pedir). Si
        // fallan, la lista se muestra igual, sin ellas.
        val categorias = async { sinFallar { categorias() }.orEmpty() }
        val incidentes = try {
            real.listar()
        } catch (e: ErrorCivika.SinConexion) {
            // Sin señal no se espera a que las categorías fallen por su cuenta: salen de la copia, como la lista.
            categorias.cancel()
            val guardada = sinFallar { cache.leerIncidentes() } ?: throw e
            return@coroutineScope guardada.copy(categorias = sinFallar { cache.leerCategorias() }.orEmpty())
        }
        sinFallar { cache.guardarIncidentes(incidentes, ahora()) }
        ListaPublica(incidentes, categorias = categorias.await())
    }

    override suspend fun categorias(): List<Categoria> {
        val categorias = try {
            real.categorias()
        } catch (e: ErrorCivika.SinConexion) {
            return sinFallar { cache.leerCategorias() }.orEmpty().ifEmpty { throw e }
        }
        sinFallar { cache.guardarCategorias(categorias) }
        return categorias
    }

    /** La copia es un extra: si el disco falla, la app sigue con lo que trae la red (o con el error de red). */
    private suspend fun <T> sinFallar(bloque: suspend () -> T): T? = try {
        bloque()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }
}
