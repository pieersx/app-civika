package pe.civika.app.e2e

import org.junit.Test
import pe.civika.app.R

/** De punta a punta: un ciudadano entra (RF-01), reporta (RF-02 a RF-06, RF-15) y sigue su reporte (RF-12, RF-10). */
class ReportarE2ETest : PruebaE2E() {

    @Test
    fun ciudadanoIniciaSesionReportaYVeSuReporteEnMisReportes() {
        arrancarApp()
        iniciarSesionDesdeBienvenida()

        abrirReporte()
        completarReporte(CATEGORIA, DESCRIPCION)

        // Sin reportes parecidos cerca, sale solo y la cola lo envía.
        esperarTexto(texto(R.string.enviado_titulo))
        esperarTexto(CODIGO)
        tocar(texto(R.string.enviado_cerrar))

        // «Mis reportes» lo muestra, y su detalle se abre.
        tocar(texto(R.string.nav_mis_reportes))
        esperarTexto(DESCRIPCION)
        tocar(DESCRIPCION)
        esperarTexto(texto(R.string.detalle_es_tuyo))
        esperarTexto(CODIGO)
    }

    @Test
    fun sinSenalElReporteQuedaGuardadoYSeEnviaSoloAlVolverLaRed() {
        mundo.iniciarSesion()
        arrancarApp()

        // Home cargó con señal y guardó la copia, con las categorías. Sin señal desde antes de abrir el formulario,
        // el paso 3 las toma de la copia (ADR-24).
        esperarTexto("Bache profundo en la pista")
        mundo.red.cortar()
        abrirReporte()
        completarReporte(CATEGORIA, DESCRIPCION)
        esperarTexto(texto(R.string.enviado_titulo_pendiente))
        esperarTexto(texto(R.string.enviado_pendiente_texto))

        mundo.red.restablecer()
        esperarTexto(texto(R.string.enviado_titulo))
        esperarTexto(CODIGO)
    }

    private companion object {
        const val CATEGORIA = "Residuos"
        const val DESCRIPCION = "Bolsas de basura rotas junto a la puerta 3"

        /** Los datos de ejemplo llegan hasta el CVK-000131: el primer reporte nuevo es el siguiente. */
        const val CODIGO = "CVK-000132"
    }
}
