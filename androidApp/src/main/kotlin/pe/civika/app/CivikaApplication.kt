package pe.civika.app

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.module.Module
import pe.civika.app.device.Notificador
import pe.civika.app.device.RegistroDispositivo
import pe.civika.app.di.appModule
import pe.civika.app.sync.ProgramadorSync
import pe.civika.app.widget.ActualizadorWidget
import pe.civika.shared.data.AuthRepository
import pe.civika.shared.data.ColaReportesRepository
import pe.civika.shared.data.SupabaseConfig
import pe.civika.shared.di.ALCANCE_APP
import pe.civika.shared.di.crearSharedModule
import pe.civika.shared.domain.EstadoEnvio
import pe.civika.shared.domain.EstadoSesion
import pe.civika.shared.domain.usuario

/** `open` solo para las pruebas E2E, que la extienden para arrancar en modo demostración con fakes (ADR-15). */
open class CivikaApplication : Application() {

    /**
     * El widget (ADR-25) se redibuja al arrancar el proceso (un push con la app cerrada no despierta a la app), al
     * iniciar o cerrar sesión (sin sesión no debe quedar a la vista el último reporte) y cuando cambia lo que espera
     * en la cola: un reporte nuevo, el que se está enviando o el que falló.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun actualizarWidgetConLaSesionYLaCola(
        widget: ActualizadorWidget,
        auth: AuthRepository,
        cola: ColaReportesRepository,
        alcance: CoroutineScope,
    ) {
        alcance.launch {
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
                .collect { widget.actualizar() }
        }
    }

    /**
     * Módulos de Koin de la app. Sin URL y clave `anon` (local.properties o variables de entorno) arranca en modo
     * demostración. Las pruebas E2E añaden al final un módulo que reemplaza lo que toca el dispositivo o la red.
     */
    protected open fun modulos(): List<Module> {
        val configuracion = if (BuildConfig.SUPABASE_URL.isNotBlank() && BuildConfig.SUPABASE_ANON_KEY.isNotBlank()) {
            SupabaseConfig(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_ANON_KEY)
        } else {
            null
        }
        return listOf(crearSharedModule(configuracion), appModule)
    }

    override fun onCreate() {
        super.onCreate()
        Notificador.crearCanal(this)

        val koin = startKoin {
            androidContext(this@CivikaApplication)
            modules(modulos())
        }.koin

        koin.get<RegistroDispositivo>().iniciar()
        // Al iniciar sesión se envía lo que haya quedado en la cola (y al abrir la app con sesión ya iniciada).
        val programador: ProgramadorSync = koin.get()
        koin.get<CoroutineScope>(ALCANCE_APP).launch {
            koin.get<AuthRepository>().sesion
                .filterIsInstance<EstadoSesion.Activa>()
                .map { it.usuario.id }
                .distinctUntilChanged()
                .collect { programador.programar() }
        }
        actualizarWidgetConLaSesionYLaCola(koin.get(), koin.get(), koin.get(), koin.get(ALCANCE_APP))
    }
}
