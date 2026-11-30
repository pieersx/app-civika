package pe.civika.app.e2e

import org.junit.Test
import pe.civika.app.R
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * RNF-11 (ADR-24): sin señal, Home y el mapa muestran la última lista guardada y avisan de cuándo es; al volver la
 * señal, la reemplazan solos.
 */
class SinConexionE2ETest : PruebaE2E() {

    @Test
    fun sinSenalInicioYMapaMuestranLaUltimaListaGuardadaConElAviso() {
        // El ciudadano abrió la app con señal hace 12 minutos; ahora está en modo avión. El segundo de más deja casi un
        // minuto de margen para que, en un CI lento, el aviso todavía diga «12 min».
        mundo.guardarCopiaDeHace(12.minutes + 1.seconds)
        mundo.red.cortar()
        arrancarApp()
        tocar(texto(R.string.explorar_sin_cuenta))

        val aviso = texto(R.string.sin_conexion_aviso_minutos, 12)
        esperarTexto(aviso)
        esperarTexto(INCIDENTE)

        // El mapa también: como lista se ven los mismos incidentes guardados.
        tocar(texto(R.string.nav_mapa))
        tocar(texto(R.string.mapa_ver_lista))
        esperarTexto(INCIDENTE)
        esperarTexto(aviso)

        // Vuelve la señal: sin tocar «Reintentar», la lista se reemplaza por la nueva y el aviso se va.
        mundo.red.restablecer()
        esperarQueDesaparezca(aviso)
        esperarTexto(INCIDENTE)
    }

    @Test
    fun sinSenalYSinNadaGuardadoInicioLoDiceEnVezDeMostrarUnaListaVacia() {
        mundo.red.cortar()
        arrancarApp()
        tocar(texto(R.string.explorar_sin_cuenta))

        esperarTexto(texto(R.string.error_sin_conexion))
    }

    private companion object {
        const val INCIDENTE = "Bache profundo en la pista"
    }
}
