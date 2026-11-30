package pe.civika.app.widget

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import pe.civika.shared.data.AuthRepository
import pe.civika.shared.data.ColaReportesRepository
import pe.civika.shared.domain.EstadoEnvio
import pe.civika.shared.domain.EstadoSesion
import pe.civika.shared.domain.usuario

/**
 * Redibuja el widget (ADR-25) sin que nadie lo pida: al arrancar el proceso (un push con la app cerrada no despierta a
 * la app), al iniciar o cerrar sesión (sin sesión no debe quedar a la vista el último reporte) y cuando cambia lo que
 * espera en la cola: un reporte nuevo, el que se está enviando o el que falló. `CivikaApplication` solo lo arranca.
 */
class RefrescoWidget(
    private val widget: ActualizadorWidget,
    private val auth: AuthRepository,
    private val cola: ColaReportesRepository,
    private val alcance: CoroutineScope,
) {
    private var observando: Job? = null

    /** Empieza a observar; si ya lo hacía, no hace nada. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun iniciar() {
        if (observando != null) return
        observando = alcance.launch {
            auth.sesion
                .filter { it !is EstadoSesion.Cargando }
                .map { it.usuario?.id }
                .distinctUntilChanged()
                .flatMapLatest { id ->
                    if (id == null) {
                        flowOf(null)
                    } else {
                        cola.observar(id).map { lista ->
                            id to lista.filter { it.estado != EstadoEnvio.ENVIADO }.map { it.clienteId to it.estado }
                        }
                    }
                }
                .distinctUntilChanged()
                // El widget es un extra: si la cola (Room) falla, deja de redibujarse solo, pero la app no se cae.
                .catch { }
                .collect { widget.actualizar() }
        }
    }
}
