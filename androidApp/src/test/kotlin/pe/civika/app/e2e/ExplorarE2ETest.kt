package pe.civika.app.e2e

import org.junit.Test
import pe.civika.app.R
import pe.civika.shared.data.RuteoDemo

/**
 * Sin cuenta también se ve el detalle de un incidente (RF-10). Es el ejemplo mínimo de E2E de `arquitectura.md` §10:
 * si cambia, actualiza también el ejemplo.
 */
class ExplorarE2ETest : PruebaE2E() {

    @Test
    fun sinCuentaSeAbreElDetalleDeUnIncidenteDesdeInicio() {
        arrancarApp()
        tocar(texto(R.string.explorar_sin_cuenta))
        tocar("Bache profundo en la pista")
        esperarTexto(texto(R.string.linea_derivado_a, RuteoDemo.MUNICIPALIDAD.nombreCorto))
    }

    @Test
    fun laLineaDeTiempoDeUnProblemaDelCampusDiceQueSeDerivoALaUnmsm() {
        arrancarApp()
        tocar(texto(R.string.explorar_sin_cuenta))
        tocar("Vereda rota junto al paradero")

        esperarTexto(texto(R.string.detalle_seguimiento))
        esperarTexto(texto(R.string.linea_derivado_a, RuteoDemo.UNMSM.nombreCorto))
        // La «i» junto a la entidad aclara que es un piloto académico (ADR-12).
        tocar(texto(R.string.aviso_piloto_cd, RuteoDemo.UNMSM.nombreCorto))
        esperarTexto(texto(R.string.aviso_piloto_texto))
        tocar(texto(R.string.aviso_piloto_entendido))
        // Los pasos que faltan también se ven, con su nombre.
        esperarTexto("En atención")
        esperarTexto("Resuelto")
    }
}
