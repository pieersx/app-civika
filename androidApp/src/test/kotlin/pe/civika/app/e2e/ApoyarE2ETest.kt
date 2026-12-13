package pe.civika.app.e2e

import android.net.Uri
import androidx.compose.ui.test.hasContentDescription
import kotlinx.coroutines.runBlocking
import org.junit.Test
import pe.civika.app.R

/** RF-07 y ADR-26: un solo «Apoyar» en el detalle, que abre una hoja con «Apoyar» y «Añadir foto (opcional)». */
class ApoyarE2ETest : PruebaE2E() {

    @Test
    fun apoyarDesdeLaHojaVuelveAlDetalleYaApoyando() {
        mundo.iniciarSesion()
        arrancarApp()
        tocar(INCIDENTE)

        tocar(texto(R.string.detalle_apoyar))
        esperarTexto(texto(R.string.apoyar_titulo))
        tocarEnHoja(texto(R.string.apoyar_titulo), texto(R.string.detalle_apoyar))

        esperarTexto(texto(R.string.aviso_apoyo_agregado))
        esperarTexto(texto(R.string.detalle_ya_apoyas))
    }

    @Test
    fun conFotosDeLaGaleriaElApoyoSaleEnLaColaYLlega() {
        mundo.iniciarSesion()
        arrancarApp()
        tocar(INCIDENTE)
        tocar(texto(R.string.detalle_apoyar))

        tocarEnHoja(texto(R.string.apoyar_titulo), texto(R.string.apoyar_anadir_foto))
        elegirFotosDeGaleria(
            texto(R.string.foto_galeria),
            listOf(Uri.parse("content://media/external/images/media/1"), Uri.parse("content://media/external/images/media/2")),
        )
        esperar(hasContentDescription(texto(R.string.foto_quitar, 2)))
        tocarEnHoja(texto(R.string.apoyar_titulo), texto(R.string.detalle_apoyar))

        // La hoja se cierra; la cola lo envía (aquí con la red simulada) y el servidor de ejemplo registra el apoyo.
        esperarQueDesaparezca(texto(R.string.apoyar_titulo))
        esperarTexto(texto(R.string.aviso_apoyo_con_fotos))
        compose.waitUntil(ESPERA_SYNC_MS) { runBlocking { mundo.incidentes.detalle(BACHE)?.yoApoyo == true } }
    }

    @Test
    fun sinCuentaApoyarPideIniciarSesionSinAbrirLaHoja() {
        arrancarApp()
        tocar(texto(R.string.explorar_sin_cuenta))
        tocar(INCIDENTE)

        tocar(texto(R.string.detalle_apoyar))

        esperarTexto(texto(R.string.login_motivo))
    }

    private companion object {
        const val INCIDENTE = "Bache profundo en la pista"
        const val BACHE = "demo-124"
        const val ESPERA_SYNC_MS = 10_000L
    }
}
