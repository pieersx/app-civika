package pe.civika.app.widget

import kotlinx.coroutines.test.runTest
import pe.civika.app.Mundo
import pe.civika.shared.data.IncidenteRepository
import pe.civika.shared.domain.ErrorCivika
import pe.civika.shared.domain.Estado
import pe.civika.shared.domain.EstadoEnvio
import pe.civika.shared.domain.EstadoWidget
import pe.civika.shared.domain.ReportePendiente
import pe.civika.shared.domain.SituacionReporte
import pe.civika.shared.domain.TipoEnvio
import kotlin.test.Test
import kotlin.test.assertEquals

class LectorEstadoWidgetTest {

    @Test
    fun conSesionMuestraSuUltimoReporte() = runTest {
        val mundo = Mundo()

        val estado = LectorEstadoWidget(mundo.auth, mundo.incidentes, mundo.cola).leer() as EstadoWidget.UltimoReporte

        // En los datos de ejemplo, Ana reportó «Rampa bloqueada por un poste», que ya se resolvió.
        assertEquals("Rampa bloqueada por un poste", estado.titulo)
        assertEquals(SituacionReporte.EnServidor(Estado.RESUELTO), estado.situacion)
        assertEquals("demo-087", estado.incidenteId)
    }

    @Test
    fun sinSesionInvitaAIngresar() = runTest {
        val mundo = Mundo(sesion = false)

        assertEquals(EstadoWidget.InvitarAIngresar, LectorEstadoWidget(mundo.auth, mundo.incidentes, mundo.cola).leer())
    }

    @Test
    fun sinSenalMuestraLoQueEsperaEnLaCola() = runTest {
        val mundo = Mundo()
        mundo.cola.encolar(pendiente(mundo.usuario.id))

        val estado = LectorEstadoWidget(mundo.auth, sinSenal(mundo.incidentes), mundo.cola).leer() as EstadoWidget.UltimoReporte

        assertEquals("Vereda rota frente a Letras", estado.titulo)
        assertEquals(SituacionReporte.EnCola(EstadoEnvio.PENDIENTE), estado.situacion)
    }

    @Test
    fun sinSenalYSinNadaEnColaNoAfirmaQueNoHayReportes() = runTest {
        val mundo = Mundo()

        assertEquals(EstadoWidget.NoDisponible, LectorEstadoWidget(mundo.auth, sinSenal(mundo.incidentes), mundo.cola).leer())
    }

    private fun sinSenal(real: IncidenteRepository) = object : IncidenteRepository by real {
        override suspend fun misIncidentes() = throw ErrorCivika.SinConexion()
    }

    private fun pendiente(usuarioId: String) = ReportePendiente(
        clienteId = "cliente-1",
        usuarioId = usuarioId,
        tipo = TipoEnvio.NUEVO,
        latitud = -12.056,
        longitud = -77.084,
        categoriaId = 1,
        categoriaNombre = "Pistas y veredas",
        descripcion = "Vereda rota frente a Letras",
        fotos = listOf("/reportes/cliente-1/0.jpg"),
        creadoEnMs = System.currentTimeMillis(),
    )
}
