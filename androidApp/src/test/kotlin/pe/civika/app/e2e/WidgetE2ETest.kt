package pe.civika.app.e2e

import org.junit.Test
import pe.civika.app.MainActivity
import pe.civika.app.R
import kotlin.test.assertTrue

/** El widget de la pantalla de inicio (ADR-25): su botón «Reportar» y cuándo se actualiza. */
class WidgetE2ETest : PruebaE2E() {

    @Test
    fun reportarDesdeElWidgetAbreElReporteEnElPasoDeLaFoto() {
        mundo.iniciarSesion()
        arrancarApp(MainActivity.intentReportar(app))

        esperarTexto(texto(R.string.foto_titulo))
        esperarTexto(texto(R.string.foto_galeria))
    }

    @Test
    fun sinSesionReportarDesdeElWidgetPideIniciarSesion() {
        arrancarApp(MainActivity.intentReportar(app))

        esperarTexto(texto(R.string.login_motivo))
    }

    @Test
    fun alEnviarseUnReporteSeActualizaElWidget() {
        mundo.iniciarSesion()
        arrancarApp(MainActivity.intentReportar(app))
        val antes = mundo.widget.veces

        completarReporte("Residuos", "Bolsas de basura rotas junto a la puerta 3")
        esperarTexto(texto(R.string.enviado_titulo))

        compose.waitUntil(5_000) { mundo.widget.veces > antes }
        assertTrue(mundo.widget.veces > antes)
    }
}
