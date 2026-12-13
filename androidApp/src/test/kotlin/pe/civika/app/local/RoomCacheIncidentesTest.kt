package pe.civika.app.local

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import pe.civika.shared.domain.CategoriasPiloto
import pe.civika.shared.domain.Estado
import pe.civika.shared.domain.Incidente
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Instant

/** La copia sin conexión guarda solo lo que cualquiera ve sin cuenta (ADR-24). */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class RoomCacheIncidentesTest {

    private val contexto: Context = ApplicationProvider.getApplicationContext()
    private val base = Room.inMemoryDatabaseBuilder(contexto, CivikaDatabase::class.java).build()
    private val cache = RoomCacheIncidentes(base.cache())

    @After
    fun cerrar() = base.close()

    @Test
    fun laFotoDePortadaNoSeGuarda() = runTest {
        // Sin señal no se puede firmar la URL: guardar la ruta (que lleva el uid del autor) no serviría de nada.
        val incidente = Incidente(
            id = "i-1",
            codigo = "CVK-000001",
            titulo = "Poste apagado",
            categoria = CategoriasPiloto.VIAL,
            estado = Estado.DERIVADO,
            apoyos = 2,
            diasAbierto = 1,
            zona = "Campus",
            entidadCorta = "UNMSM",
            fotoPortada = "uid-autor/cliente/0.jpg",
        )

        cache.guardarIncidentes(listOf(incidente), Instant.parse("2026-12-13T12:00:00Z"))

        val guardado = assertNotNull(cache.leerIncidentes()).incidentes.single()
        assertEquals("UNMSM", guardado.entidadCorta)
        assertNull(guardado.fotoPortada)
    }
}
