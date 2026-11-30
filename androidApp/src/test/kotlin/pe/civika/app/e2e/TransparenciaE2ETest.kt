package pe.civika.app.e2e

import androidx.compose.ui.test.hasContentDescription
import org.junit.Test
import pe.civika.app.R

/** RF-14: sin cuenta se abren los Indicadores públicos por Zona desde Inicio. */
class TransparenciaE2ETest : PruebaE2E() {

    @Test
    fun sinCuentaSeVenLosIndicadoresPorZonaDesdeInicio() {
        arrancarApp()
        tocar(texto(R.string.explorar_sin_cuenta))
        tocar(texto(R.string.transparencia_abrir))

        // Datos de ejemplo: 5 incidentes en los alrededores (la primera Zona) y 4 en el campus, bajo el umbral.
        esperar(hasContentDescription(recibidosAlrededores))
        tocar("Ciudad Universitaria UNMSM")
        esperarTexto(texto(R.string.transparencia_insuficiente_titulo))
    }

    @Test
    fun sinSenalMuestraUnErrorYAlReintentarConRedAparecenLasCifras() {
        mundo.iniciarSesion()
        arrancarApp()
        esperarTexto("Bache profundo en la pista")

        mundo.red.cortar()
        tocar(texto(R.string.transparencia_abrir))
        esperarTexto(texto(R.string.transparencia_error_titulo))
        esperarTexto(texto(R.string.error_sin_conexion))

        mundo.red.restablecer()
        tocar(texto(R.string.reintentar))
        esperar(hasContentDescription(recibidosAlrededores))
    }

    private val recibidosAlrededores
        get() = texto(R.string.transparencia_cd_indicador, texto(R.string.transparencia_recibidos), "5 incidentes")
}
