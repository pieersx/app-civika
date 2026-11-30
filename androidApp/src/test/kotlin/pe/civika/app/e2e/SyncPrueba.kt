package pe.civika.app.e2e

import android.content.Context
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import pe.civika.app.sync.ProgramadorSync
import pe.civika.app.sync.ReporteSyncWorker
import java.util.Collections

/**
 * Reemplaza a WorkManager en las pruebas E2E, pero corre el [ReporteSyncWorker] real. Imita la restricción
 * `CONNECTED`: un envío programado sin red espera a que vuelva la señal. Como `APPEND_OR_REPLACE`, los envíos se
 * ejecutan de a uno. Si el worker pide reintentar, se reprograma tras [REINTENTO_MS] (en vez del backoff de 30 s, que
 * haría lentas las pruebas) y, como siempre, espera a que haya red.
 */
class SyncPrueba(private val contexto: Context, private val red: RedSimulada) : ProgramadorSync {
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pedidos = Channel<Unit>(Channel.CONFLATED)

    /** Excepciones del worker. WorkManager las tragaría; aquí [PruebaE2E] hace fallar la prueba con ellas. */
    val fallas: MutableList<Throwable> = Collections.synchronizedList(mutableListOf())

    init {
        alcance.launch {
            for (pedido in pedidos) {
                red.conectada.first { it }
                val resultado = try {
                    TestListenableWorkerBuilder<ReporteSyncWorker>(contexto).build().doWork()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    fallas += e
                    ListenableWorker.Result.failure()
                }
                if (resultado is ListenableWorker.Result.Retry) {
                    alcance.launch {
                        delay(REINTENTO_MS)
                        programar()
                    }
                }
            }
        }
    }

    override fun programar() {
        pedidos.trySend(Unit)
    }

    /** Detiene la cola y espera a que termine el envío en curso, para poder cerrar Room sin carreras. */
    fun detener() = runBlocking { alcance.coroutineContext.job.cancelAndJoin() }

    private companion object {
        const val REINTENTO_MS = 200L
    }
}
