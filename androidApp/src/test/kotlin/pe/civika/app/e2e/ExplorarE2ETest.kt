package pe.civika.app.e2e

import org.junit.Test
import pe.civika.app.R
import pe.civika.shared.data.ENTIDAD_PILOTO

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
        esperarTexto(texto(R.string.detalle_entidad, ENTIDAD_PILOTO))
    }
}
