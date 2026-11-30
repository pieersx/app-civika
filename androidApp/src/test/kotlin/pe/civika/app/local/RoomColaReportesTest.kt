package pe.civika.app.local

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import pe.civika.app.FakeAlmacenFotos
import pe.civika.shared.domain.CategoriasPiloto
import pe.civika.shared.domain.ReportePendiente
import pe.civika.shared.domain.SugerenciaRegistrada
import pe.civika.shared.domain.TipoEnvio
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** La cola de Room guarda todo lo que el envío necesita, también sin señal y aunque el proceso muera (ADR-6). */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class RoomColaReportesTest {

    private val contexto: Context = ApplicationProvider.getApplicationContext()
    private val base = Room.inMemoryDatabaseBuilder(contexto, CivikaDatabase::class.java).build()
    private val cola = RoomColaReportes(base.reportes(), {}, FakeAlmacenFotos())

    @After
    fun cerrar() = base.close()

    @Test
    fun laSugerenciaDeCategoriaEsperaEnLaColaHastaEnviarse() = runTest {
        val reporte = pendiente()

        cola.encolar(reporte)

        val guardado = cola.observarUno("cliente-1").first()!!
        assertEquals(SugerenciaRegistrada(CategoriasPiloto.VIAL.id, 0.75f), guardado.sugerencia)
    }

    @Test
    fun unaFilaConMediaSugerenciaSeLeeSinSugerencia() {
        val fila = pendiente().aEntidad()

        assertNull(fila.copy(confianza = null).aDominio().sugerencia)
        assertNull(fila.copy(categoriaSugeridaId = null).aDominio().sugerencia)
        assertNull(fila.copy(confianza = 1.5f).aDominio().sugerencia)
    }

    private fun pendiente() = ReportePendiente(
        clienteId = "cliente-1",
        usuarioId = "usuario-1",
        tipo = TipoEnvio.NUEVO,
        latitud = -12.0565,
        longitud = -77.0844,
        categoriaId = CategoriasPiloto.RESIDUOS.id,
        categoriaNombre = CategoriasPiloto.RESIDUOS.nombre,
        descripcion = "Bolsas de basura junto a la puerta 3",
        fotos = listOf("/reportes/cliente-1/0.jpg"),
        sugerencia = SugerenciaRegistrada(CategoriasPiloto.VIAL.id, 0.75f),
    )
}
