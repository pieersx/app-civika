package pe.civika.app.feature.mapa

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import pe.civika.app.Mundo
import pe.civika.app.PruebaViewModel
import pe.civika.app.RepoConPortadas
import pe.civika.app.ui.components.urlDe
import pe.civika.shared.data.IncidenteRepository
import pe.civika.shared.domain.CategoriasPiloto
import pe.civika.shared.domain.ErrorCivika
import pe.civika.shared.domain.Familia
import pe.civika.shared.domain.ListaPublica
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class MapaViewModelTest : PruebaViewModel() {

    private val mundo = Mundo(sesion = false)
    private val vm = MapaViewModel(mundo.incidentes, mundo.conectividad)

    @Test
    fun cargaLosIncidentesPublicosYLasCategorias() = runTest {
        val estado = vm.estado.value

        assertEquals(false, estado.cargando)
        assertTrue(estado.todos.isNotEmpty())
        assertEquals(CategoriasPiloto.todas.size, estado.categorias.size)
        assertTrue(estado.visibles.size == estado.todos.size)
    }

    @Test
    fun elFiltroPorCategoriaYPorFamiliaSeCombinan() = runTest {
        vm.alternarCategoria("residuos")
        assertTrue(vm.estado.value.visibles.all { it.categoria.serviceCode == "residuos" })

        vm.alternarFamilia(Familia.EN_ATENCION)
        assertTrue(vm.estado.value.visibles.all { it.estado.familia == Familia.EN_ATENCION })

        vm.limpiarFiltros()
        assertEquals(vm.estado.value.todos.size, vm.estado.value.visibles.size)
    }

    @Test
    fun seleccionarUnIncidenteFiltradoLoQuitaDeLaSeleccion() = runTest {
        val vial = vm.estado.value.todos.first { it.categoria.serviceCode == "vial" }
        vm.seleccionar(vial.id)
        assertEquals(vial.id, vm.estado.value.seleccionado?.id)

        vm.alternarCategoria("residuos")

        assertNull(vm.estado.value.seleccionado)
    }

    @Test
    fun verComoListaEsUnaAlternativaAccesibleQueSeAlterna() = runTest {
        vm.alternarLista()
        assertTrue(vm.estado.value.verComoLista)
        vm.alternarLista()
        assertEquals(false, vm.estado.value.verComoLista)
    }

    @Test
    fun siFallaLaRedSinListaGuardadaMuestraElErrorYPermiteReintentar() = runTest {
        var falla = true
        val repo = object : IncidenteRepository by mundo.incidentes {
            override suspend fun listarConOrigen(): ListaPublica =
                if (falla) throw ErrorCivika.SinConexion() else mundo.incidentes.listarConOrigen()
        }
        val vmConFallo = MapaViewModel(repo, mundo.conectividad)
        assertIs<ErrorCivika.SinConexion>(vmConFallo.estado.value.error)

        falla = false
        vmConFallo.cargar()

        assertNull(vmConFallo.estado.value.error)
        assertTrue(vmConFallo.estado.value.todos.isNotEmpty())
    }

    @Test
    fun lasCategoriasSalenDeLaListaSinPedirlasOtraVez() = runTest {
        var pedidas = 0
        val repo = object : IncidenteRepository by mundo.incidentes {
            override suspend fun categorias() = mundo.incidentes.categorias().also { pedidas++ }
            override suspend fun listarConOrigen() = ListaPublica(mundo.incidentes.listar(), categorias = categorias())
        }

        val estado = MapaViewModel(repo, mundo.conectividad).estado.value

        assertEquals(CategoriasPiloto.todas.size, estado.categorias.size)
        assertEquals(1, pedidas)
    }

    @Test
    fun lasMiniaturasDeLaListaSeFirmanEnUnSoloLote() = runTest {
        val repo = RepoConPortadas(mundo.demo)

        val estado = MapaViewModel(repo, mundo.conectividad).estado.value

        assertEquals(1, repo.lotes.size)
        assertEquals(estado.todos.mapNotNull { it.fotoPortada }.toSet(), repo.lotes.single().toSet())
        assertTrue(estado.todos.all { estado.portadas.urlDe(it) == "https://firmada/${it.fotoPortada}" })
    }

    @Test
    fun conRedLosDatosNoVienenDeLaCopia() = runTest {
        assertNull(vm.estado.value.guardadaEn)
    }

    @Test
    fun sinRedMuestraLaUltimaListaGuardadaConSuFechaYLasCategoriasGuardadas() = runTest {
        val guardada = mundo.incidentes.listar()
        val sinRed = object : IncidenteRepository by mundo.incidentes {
            override suspend fun listarConOrigen() = ListaPublica(guardada, GUARDADA_EN, categorias = CategoriasPiloto.todas)
            override suspend fun categorias() = throw ErrorCivika.SinConexion()
        }

        val estado = MapaViewModel(sinRed, mundo.conectividad).estado.value

        assertNull(estado.error)
        assertEquals(GUARDADA_EN, estado.guardadaEn)
        assertEquals(guardada, estado.todos)
        assertEquals(CategoriasPiloto.todas.size, estado.categorias.size)
    }

    @Test
    fun alVolverLaRedRecargarReemplazaLaListaYQuitaElAviso() = runTest {
        var conRed = false
        val repo = object : IncidenteRepository by mundo.incidentes {
            override suspend fun listarConOrigen() =
                if (conRed) mundo.incidentes.listarConOrigen() else ListaPublica(emptyList(), GUARDADA_EN)
        }
        val vmSinRed = MapaViewModel(repo, mundo.conectividad)
        assertEquals(GUARDADA_EN, vmSinRed.estado.value.guardadaEn)

        conRed = true
        vmSinRed.cargar()

        assertNull(vmSinRed.estado.value.guardadaEn)
        assertTrue(vmSinRed.estado.value.todos.isNotEmpty())
    }

    @Test
    fun siMuestraLaCopiaAlVolverLaRedRecargaSolaYReemplazaLaLista() = runTest {
        mundo.conectividad.conectada.value = false
        var conRed = false
        val repo = object : IncidenteRepository by mundo.incidentes {
            override suspend fun listarConOrigen() =
                if (conRed) mundo.incidentes.listarConOrigen() else ListaPublica(emptyList(), GUARDADA_EN)
        }
        val vmSinRed = MapaViewModel(repo, mundo.conectividad)
        assertEquals(GUARDADA_EN, vmSinRed.estado.value.guardadaEn)

        conRed = true
        mundo.conectividad.conectada.value = true

        assertNull(vmSinRed.estado.value.guardadaEn)
        assertTrue(vmSinRed.estado.value.todos.isNotEmpty())
    }

    @Test
    fun siLaRedVuelveMientrasCargaSinSenalLaRespuestaViejaNoTapaLaNueva() = runTest {
        mundo.conectividad.conectada.value = false
        val sinRed = CompletableDeferred<ListaPublica>()
        var conRed = false
        val repo = object : IncidenteRepository by mundo.incidentes {
            override suspend fun listarConOrigen() = if (conRed) mundo.incidentes.listarConOrigen() else sinRed.await()
        }
        val vmSinRed = MapaViewModel(repo, mundo.conectividad)
        assertTrue(vmSinRed.estado.value.cargando)

        conRed = true
        mundo.conectividad.conectada.value = true
        sinRed.complete(ListaPublica(emptyList(), GUARDADA_EN)) // la carga sin señal termina tarde, con la copia

        assertNull(vmSinRed.estado.value.guardadaEn)
        assertTrue(vmSinRed.estado.value.todos.isNotEmpty())
    }

    @Test
    fun conLaListaDeLaRedNoRecargaCuandoLaSenalVaYViene() = runTest {
        var cargas = 0
        val repo = object : IncidenteRepository by mundo.incidentes {
            override suspend fun listarConOrigen() = mundo.incidentes.listarConOrigen().also { cargas++ }
        }
        MapaViewModel(repo, mundo.conectividad)

        mundo.conectividad.conectada.value = false
        mundo.conectividad.conectada.value = true

        assertEquals(1, cargas)
    }

    private companion object {
        val GUARDADA_EN = Instant.parse("2026-12-01T15:00:00Z")
    }
}
