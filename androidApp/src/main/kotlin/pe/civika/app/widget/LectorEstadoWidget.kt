package pe.civika.app.widget

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import pe.civika.shared.data.AuthRepository
import pe.civika.shared.data.ColaReportesRepository
import pe.civika.shared.data.IncidenteRepository
import pe.civika.shared.domain.EstadoSesion
import pe.civika.shared.domain.EstadoWidget
import pe.civika.shared.domain.estadoDelWidget
import pe.civika.shared.domain.usuario

/** Junta lo que necesita [estadoDelWidget]: la sesión, «Mis reportes» del servidor y la cola del celular. */
class LectorEstadoWidget(
    private val auth: AuthRepository,
    private val incidentes: IncidenteRepository,
    private val cola: ColaReportesRepository,
) {
    suspend fun leer(): EstadoWidget {
        // Al arrancar el proceso solo por el widget, la sesión guardada tarda un momento en leerse.
        val sesion = withTimeoutOrNull(ESPERA_SESION_MS) { auth.sesion.first { it !is EstadoSesion.Cargando } }
            ?: EstadoSesion.Cargando
        val usuario = sesion.usuario ?: return estadoDelWidget(sesion, misIncidentes = null, enCola = emptyList())
        val mios = try {
            incidentes.misIncidentes()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Sin señal (o cualquier otro fallo) el widget no se rompe: muestra lo que haya en la cola.
            null
        }
        return estadoDelWidget(sesion, mios, cola.observar(usuario.id).first())
    }

    private companion object {
        const val ESPERA_SESION_MS = 15_000L
    }
}
