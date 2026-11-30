package pe.civika.app.feature.transparencia

import kotlinx.coroutines.test.runTest
import pe.civika.app.Mundo
import pe.civika.app.PruebaViewModel
import pe.civika.shared.data.IncidenteRepository
import pe.civika.shared.domain.CifrasZona
import pe.civika.shared.domain.ErrorCivika
import pe.civika.shared.domain.IndicadorPublico
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class TransparenciaViewModelTest : PruebaViewModel() {

    @Test
    fun sinSesionMuestraCadaZonaConSusCifrasOSinDatosSuficientes() = runTest {
        // Datos de ejemplo: 5 incidentes en los alrededores (uno rechazado, ninguno resuelto) y 4 en el campus.
        val mundo = Mundo(sesion = false)

        val listo = assertIs<TransparenciaUiState.Listo>(TransparenciaViewModel(mundo.incidentes).estado.value)

        assertEquals(
            listOf(
                IndicadorPublico("Alrededores de la Ciudad Universitaria", CifrasZona(5, 0, null, null)),
                IndicadorPublico("Ciudad Universitaria UNMSM", cifras = null),
            ),
            listo.zonas,
        )
    }

    @Test
    fun sinRedMuestraUnErrorEnVezDeCeros() = runTest {
        val mundo = Mundo(sesion = false)
        val sinRed = object : IncidenteRepository by mundo.incidentes {
            override suspend fun indicadoresPublicos(): List<IndicadorPublico> = throw ErrorCivika.SinConexion()
        }

        val estado = TransparenciaViewModel(sinRed).estado.value

        assertIs<ErrorCivika.SinConexion>(assertIs<TransparenciaUiState.Error>(estado).error)
    }

    @Test
    fun alReintentarConRedVuelvenLasCifras() = runTest {
        val mundo = Mundo(sesion = false)
        var falla = true
        val redIntermitente = object : IncidenteRepository by mundo.incidentes {
            override suspend fun indicadoresPublicos(): List<IndicadorPublico> =
                if (falla) throw ErrorCivika.SinConexion() else mundo.incidentes.indicadoresPublicos()
        }
        val viewModel = TransparenciaViewModel(redIntermitente)
        assertIs<TransparenciaUiState.Error>(viewModel.estado.value)

        falla = false
        viewModel.reintentar()

        assertEquals(2, assertIs<TransparenciaUiState.Listo>(viewModel.estado.value).zonas.size)
    }

    @Test
    fun sinZonasMuestraElEstadoVacio() = runTest {
        val mundo = Mundo(sesion = false)
        val sinZonas = object : IncidenteRepository by mundo.incidentes {
            override suspend fun indicadoresPublicos(): List<IndicadorPublico> = emptyList()
        }

        assertIs<TransparenciaUiState.Vacio>(TransparenciaViewModel(sinZonas).estado.value)
    }
}
