package pe.civika.app.e2e

import org.junit.Test
import pe.civika.app.R
import pe.civika.shared.data.RuteoDemo

/**
 * De punta a punta: un ciudadano entra (RF-01), reporta en 3 pasos (RF-02 a RF-06, RF-15, ADR-26) y sigue su reporte
 * (RF-12, RF-10).
 */
class ReportarE2ETest : PruebaE2E() {

    @Test
    fun ciudadanoReportaEnTresPasosYTerminaEnElDetalleConElAvisoYQuienLoAtiende() {
        arrancarApp()
        iniciarSesionDesdeBienvenida()

        abrirReporte()
        hastaRevisar(CATEGORIA, DESCRIPCION)

        // Antes de enviar ya se sabe a quién llega: el centro de la zona piloto es el campus.
        esperarTexto(texto(R.string.revisar_atendera, RuteoDemo.UNMSM.nombre))
        // Junto al nombre, la «i» aclara que es un piloto académico: la entidad aún no recibe los reportes (ADR-12).
        tocar(texto(R.string.aviso_piloto_cd, RuteoDemo.UNMSM.nombre))
        esperarTexto(texto(R.string.aviso_piloto_texto))
        tocar(texto(R.string.aviso_piloto_entendido))
        esperarQueDesaparezca(texto(R.string.aviso_piloto_texto))
        tocar(texto(R.string.revisar_enviar))

        // Sin pantalla de confirmación: el detalle del reporte, con el aviso del código y del responsable.
        esperarTexto(texto(R.string.reporte_aviso_enviado, CODIGO, RuteoDemo.UNMSM.nombreCorto))
        esperarTexto(texto(R.string.detalle_es_tuyo))
        esperarTexto(texto(R.string.linea_derivado_a, RuteoDemo.UNMSM.nombreCorto))

        // «Mis reportes» lo muestra, y su detalle se abre.
        tocar(texto(R.string.volver))
        tocar(texto(R.string.nav_mis_reportes))
        esperarTexto(DESCRIPCION)
        tocar(DESCRIPCION)
        esperarTexto(CODIGO)
    }

    @Test
    fun sinSenalElReporteQuedaGuardadoEnMisReportesYSeEnviaSoloAlVolverLaRed() {
        mundo.iniciarSesion()
        arrancarApp()

        // Home cargó con señal y guardó la copia, con las categorías. Sin señal desde antes de abrir el formulario,
        // el paso 1 las toma de la copia (ADR-24).
        esperarTexto("Bache profundo en la pista")
        mundo.red.cortar()
        abrirReporte()
        completarReporte(CATEGORIA, DESCRIPCION)

        esperarTexto(texto(R.string.reporte_aviso_guardado))
        esperarTexto(DESCRIPCION)

        // Al volver la señal sale solo: «Mis reportes» pasa a mostrarlo como enviado y su detalle tiene el código.
        mundo.red.restablecer()
        esperarTexto(texto(R.string.mis_reportes_relacion_autor))
        tocar(DESCRIPCION)
        esperarTexto(CODIGO)
    }

    private companion object {
        const val CATEGORIA = "Residuos"
        const val DESCRIPCION = "Bolsas de basura rotas junto a la puerta 3"

        /** Los datos de ejemplo llegan hasta el CVK-000131: el primer reporte nuevo es el siguiente. */
        const val CODIGO = "CVK-000132"
    }
}
