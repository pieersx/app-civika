package pe.civika.app.widget

import pe.civika.app.R
import pe.civika.shared.domain.Estado
import pe.civika.shared.domain.EstadoEnvio
import pe.civika.shared.domain.SituacionReporte
import kotlin.test.Test
import kotlin.test.assertEquals

/** El widget dice el estado con la forma de su señal además de la palabra (sistema de diseño, ADR-25). */
class SenalWidgetTest {

    @Test
    fun losEstadosAbiertosVanConTriangulo() {
        listOf(Estado.REPORTADO, Estado.EN_REVISION, Estado.DERIVADO).forEach {
            assertEquals(R.drawable.senal_abierto, senalDelWidget(SituacionReporte.EnServidor(it)))
        }
    }

    @Test
    fun enAtencionVaConRomboResueltoConCirculoYRechazadoConCuadrado() {
        assertEquals(R.drawable.senal_en_atencion, senalDelWidget(SituacionReporte.EnServidor(Estado.EN_ATENCION)))
        assertEquals(R.drawable.senal_resuelto, senalDelWidget(SituacionReporte.EnServidor(Estado.RESUELTO)))
        assertEquals(R.drawable.senal_rechazado, senalDelWidget(SituacionReporte.EnServidor(Estado.RECHAZADO)))
    }

    @Test
    fun loQueEsperaEnLaColaVaConReloj() {
        EstadoEnvio.entries.forEach {
            assertEquals(R.drawable.senal_en_cola, senalDelWidget(SituacionReporte.EnCola(it)))
        }
    }
}
