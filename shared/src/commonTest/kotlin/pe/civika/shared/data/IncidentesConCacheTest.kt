package pe.civika.shared.data

import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import pe.civika.shared.domain.ErrorCivika
import pe.civika.shared.domain.Incidente
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** RNF-11, ADR-24: sin señal se ve la última lista pública que se cargó, con su fecha. */
class IncidentesConCacheTest {

    private var ahora = Instant.parse("2026-12-01T15:00:00Z")
    private val demo = DatosDemo { ahora }
    private val fake = FakeIncidenteRepository(demo)
    private var conRed = true

    /** El repositorio real, que sin señal lanza `SinConexion` como `SupabaseIncidenteRepository`. */
    private val real = object : IncidenteRepository by fake {
        override suspend fun listar(): List<Incidente> = if (conRed) fake.listar() else throw ErrorCivika.SinConexion()

        override suspend fun categorias() = if (conRed) fake.categorias() else throw ErrorCivika.SinConexion()
    }
    private val cache = FakeCacheIncidentes()
    private val repositorio = IncidentesConCache(real, cache, ahora = { ahora })

    @Test
    fun sinRedDevuelveLaUltimaListaCargadaConLaFechaEnQueSeGuardo() = runTest {
        val cargada = repositorio.listarConOrigen()
        val guardadaEn = ahora

        conRed = false
        ahora += 12.minutes
        val sinRed = repositorio.listarConOrigen()

        assertNull(cargada.guardadaEn, "con red la lista no viene de la copia")
        assertEquals(cargada.incidentes, sinRed.incidentes)
        assertEquals(guardadaEn, sinRed.guardadaEn)
    }

    @Test
    fun sinRedYSinNadaGuardadoPropagaElErrorEnVezDeInventarUnaLista() = runTest {
        conRed = false

        assertFailsWith<ErrorCivika.SinConexion> { repositorio.listarConOrigen() }
    }

    @Test
    fun alVolverLaRedLaListaNuevaReemplazaEnteraALaGuardada() = runTest {
        repositorio.listarConOrigen()
        val resuelto = demo.incidentes.value.first()
        demo.incidentes.update { lista -> lista.filterNot { it.id == resuelto.id } }
        ahora += 5.minutes

        val nueva = repositorio.listarConOrigen()
        conRed = false
        val sinRed = repositorio.listarConOrigen()

        assertNull(nueva.guardadaEn)
        assertEquals(nueva.incidentes, sinRed.incidentes, "nunca una mezcla de la copia vieja y la nueva")
        assertTrue(sinRed.incidentes.none { it.id == resuelto.id })
        assertEquals(ahora, sinRed.guardadaEn)
    }

    @Test
    fun listarSinRedNoDevuelveLaCopiaSinDecirDeCuandoEs() = runTest {
        repositorio.listarConOrigen()

        conRed = false

        assertFailsWith<ErrorCivika.SinConexion> { repositorio.listar() }
    }

    @Test
    fun unErrorQueNoEsDeRedNoSeTapaConLaCopia() = runTest {
        repositorio.listarConOrigen()
        val conError = IncidentesConCache(
            object : IncidenteRepository by fake {
                override suspend fun listar(): List<Incidente> = throw ErrorCivika.Desconocido(IllegalStateException())
            },
            cache,
        )

        assertFailsWith<ErrorCivika.Desconocido> { conError.listarConOrigen() }
    }

    @Test
    fun sinRedLasCategoriasSalenDeLaCopia() = runTest {
        val cargadas = repositorio.categorias()

        conRed = false

        assertEquals(cargadas, repositorio.categorias())
    }

    @Test
    fun alListarConRedTambienSeGuardanLasCategoriasParaReportarSinSenal() = runTest {
        repositorio.listarConOrigen()

        conRed = false

        assertEquals(fake.categorias(), repositorio.categorias())
    }

    @Test
    fun laListaTraeSusCategoriasDeLaRedOSinRedLasGuardadas() = runTest {
        val conRedLista = repositorio.listarConOrigen()

        conRed = false
        val sinRedLista = repositorio.listarConOrigen()

        assertEquals(fake.categorias(), conRedLista.categorias)
        assertEquals(fake.categorias(), sinRedLista.categorias)
    }

    @Test
    fun siFallanLasCategoriasLaListaSeMuestraIgualSinEllas() = runTest {
        val sinCategorias = IncidentesConCache(
            object : IncidenteRepository by fake {
                override suspend fun categorias() = throw ErrorCivika.Desconocido(IllegalStateException())
            },
            cache,
        )

        val lista = sinCategorias.listarConOrigen()

        assertEquals(fake.listar(), lista.incidentes)
        assertTrue(lista.categorias.isEmpty())
    }

    @Test
    fun sinRedConLaListaGuardadaPeroSinCategoriasDevuelveLaListaSinEllas() = runTest {
        cache.guardarIncidentes(fake.listar(), ahora)
        conRed = false

        val lista = repositorio.listarConOrigen()

        assertEquals(fake.listar(), lista.incidentes)
        assertTrue(lista.categorias.isEmpty())
    }

    @Test
    fun sinRedYSinCategoriasGuardadasPropagaElError() = runTest {
        conRed = false

        assertFailsWith<ErrorCivika.SinConexion> { repositorio.categorias() }
    }

    @Test
    fun siElDiscoFallaConRedLaListaSeMuestraIgual() = runTest {
        val discoRoto = object : CacheIncidentes by cache {
            override suspend fun guardarIncidentes(incidentes: List<Incidente>, guardadaEn: Instant) = throw IllegalStateException("disco lleno")
        }

        val lista = IncidentesConCache(real, discoRoto).listarConOrigen()

        assertEquals(fake.listar(), lista.incidentes)
    }
}
