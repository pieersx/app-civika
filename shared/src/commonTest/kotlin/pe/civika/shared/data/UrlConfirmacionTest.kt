package pe.civika.shared.data

import kotlin.test.Test
import kotlin.test.assertEquals

/** El enlace de «confirma tu correo» lleva a la página del panel que solo dice que ya puede entrar en la app. */
class UrlConfirmacionTest {

    @Test
    fun elRegistroVuelveALaPaginaDeCorreoConfirmadoDelPanel() {
        assertEquals("https://civika-panel.vercel.app/confirmado", URL_CORREO_CONFIRMADO)
    }
}
