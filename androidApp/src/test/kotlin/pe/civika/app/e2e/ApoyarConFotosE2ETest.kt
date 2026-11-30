package pe.civika.app.e2e

import android.net.Uri
import kotlinx.coroutines.runBlocking
import org.junit.Test
import pe.civika.app.R

/** RF-07 (tablero `AgregarFotos`): desde el detalle se apoya un incidente sumando fotos o sin ellas. */
class ApoyarConFotosE2ETest : PruebaE2E() {

    @Test
    fun apoyarSinFotosVuelveAlDetalleYaApoyando() {
        mundo.iniciarSesion()
        arrancarApp()
        tocar(INCIDENTE)

        tocar(texto(R.string.detalle_apoyar_con_fotos))
        esperarTexto(texto(R.string.apoyar_fotos_titulo))
        tocar(texto(R.string.apoyar_fotos_sin_fotos))

        // Al volver, el detalle se recarga y ya muestra el apoyo.
        esperarTexto(texto(R.string.detalle_ya_apoyas))
    }

    @Test
    fun conVariasFotosDeLaGaleriaElApoyoSaleEnLaColaYLlega() {
        mundo.iniciarSesion()
        arrancarApp()
        tocar(INCIDENTE)
        tocar(texto(R.string.detalle_apoyar_con_fotos))

        elegirFotosDeGaleria(
            texto(R.string.apoyar_fotos_galeria),
            listOf(Uri.parse("content://media/external/images/media/1"), Uri.parse("content://media/external/images/media/2")),
        )
        esperarTexto(texto(R.string.apoyar_fotos_contador, 2, 3))
        tocar(texto(R.string.apoyar_fotos_enviar))

        // Se vuelve al detalle; la cola lo envía (aquí con la red simulada) y el servidor de ejemplo registra el apoyo.
        esperarQueDesaparezca(texto(R.string.apoyar_fotos_titulo))
        compose.waitUntil(ESPERA_SYNC_MS) { runBlocking { mundo.incidentes.detalle(BACHE)?.yoApoyo == true } }
    }

    private companion object {
        const val INCIDENTE = "Bache profundo en la pista"
        const val BACHE = "demo-124"
        const val ESPERA_SYNC_MS = 10_000L
    }
}
