package pe.civika.app

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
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
import pe.civika.app.widget.RefrescoWidget
import pe.civika.shared.data.AuthRepository
import pe.civika.shared.data.SupabaseConfig
import pe.civika.shared.di.ALCANCE_APP
import pe.civika.shared.di.crearSharedModule
import pe.civika.shared.domain.EstadoSesion

/** `open` solo para las pruebas E2E, que la extienden para arrancar en modo demostración con fakes (ADR-15). */
open class CivikaApplication : Application() {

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
        koin.get<RefrescoWidget>().iniciar()
    }
}
