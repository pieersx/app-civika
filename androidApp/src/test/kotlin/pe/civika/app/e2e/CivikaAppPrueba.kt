package pe.civika.app.e2e

import org.koin.core.module.Module
import pe.civika.app.CivikaApplication
import pe.civika.app.di.appModule
import pe.civika.shared.di.crearSharedModule

/**
 * La `Application` de los E2E: la misma app, siempre en modo demostración (aunque `local.properties` tenga claves de
 * Supabase) y con el [MundoDemo] encima. Se activa con `@Config(application = CivikaAppPrueba::class)`, que ya pone
 * [PruebaE2E].
 */
class CivikaAppPrueba : CivikaApplication() {
    lateinit var mundo: MundoDemo
        private set

    override fun modulos(): List<Module> {
        mundo = MundoDemo(this)
        return listOf(crearSharedModule(null), appModule, mundo.modulo())
    }
}
