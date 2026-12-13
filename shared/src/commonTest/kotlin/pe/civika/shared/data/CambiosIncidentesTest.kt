package pe.civika.shared.data

import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import pe.civika.shared.domain.CategoriasPiloto
import pe.civika.shared.domain.ErrorCivika
import pe.civika.shared.domain.ReporteNuevo
import pe.civika.shared.domain.ZonaPiloto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** Un reporte o un apoyo que llega al servidor avisa a las pantallas que muestran incidentes para que se recarguen. */
class CambiosIncidentesTest {

    private val demo = DatosDemo()
    private val cambios = ContadorDeCambios()

    @Test
    fun crearUnReporteAvisaQueLosIncidentesCambiaron() = runTest {
        val reportes = ReportesQueAvisan(FakeReporteRepository(demo), cambios)
        FakeAuthRepository(demo).iniciarSesion("ana@unmsm.edu.pe", "secreto123")

        reportes.crear(nuevo())

        assertEquals(1, cambios.veces)
    }

    @Test
    fun apoyarUnIncidenteAvisaQueLosIncidentesCambiaron() = runTest {
        val incidentes = IncidentesQueAvisan(FakeIncidenteRepository(demo), cambios)
        FakeAuthRepository(demo).iniciarSesion("ana@unmsm.edu.pe", "secreto123")
        incidentes.apoyar("apoyo-1", "demo-124")

        assertEquals(1, cambios.veces)
    }

    @Test
    fun siElEnvioFallaNoAvisa() = runTest {
        // Sin sesión, el servidor rechaza el reporte: la lista no cambió.
        val reportes = ReportesQueAvisan(FakeReporteRepository(demo), cambios)

        assertFailsWith<ErrorCivika> { reportes.crear(nuevo()) }

        assertEquals(0, cambios.veces)
    }

    @Test
    fun quienEscuchaRecibeElAviso() = runTest(UnconfinedTestDispatcher()) {
        val enMemoria = CambiosIncidentesEnMemoria()
        val recibido = async { enMemoria.cambios.first() }

        enMemoria.avisar()

        assertEquals(Unit, recibido.await())
    }

    private fun nuevo() = ReporteNuevo(
        clienteId = "cliente-1",
        latitud = ZonaPiloto.centro.latitud,
        longitud = ZonaPiloto.centro.longitud,
        categoriaId = CategoriasPiloto.RESIDUOS.id,
        descripcion = "Bolsas de basura rotas junto a la puerta 3",
        fotos = listOf("fotos/u/cliente-1/0.jpg"),
    )

    private class ContadorDeCambios : CambiosIncidentes {
        var veces = 0
        override val cambios = kotlinx.coroutines.flow.emptyFlow<Unit>()
        override fun avisar() {
            veces++
        }
    }
}
