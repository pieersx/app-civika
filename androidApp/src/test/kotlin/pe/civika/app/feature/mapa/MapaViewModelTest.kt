package pe.civika.app.feature.mapa

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import pe.civika.app.Mundo
import pe.civika.app.PruebaViewModel
import pe.civika.app.RepoConPortadas
import pe.civika.app.ui.components.urlDe
import pe.civika.shared.data.FakeReporteRepository
import pe.civika.shared.data.IncidenteRepository
import pe.civika.app.reporteDeResiduos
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
    private val vm = MapaViewModel(mundo.incidentes, mundo.conectividad, mundo.cambios)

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
        val vmConFallo = MapaViewModel(repo, mundo.conectividad, mundo.cambios)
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

        val estado = MapaViewModel(repo, mundo.conectividad, mundo.cambios).estado.value

        assertEquals(CategoriasPiloto.todas.size, estado.categorias.size)
        assertEquals(1, pedidas)
    }

    @Test
    fun lasMiniaturasDeLaListaSeFirmanEnUnSoloLote() = runTest {
        val repo = RepoConPortadas(mundo.demo)

        val estado = MapaViewModel(repo, mundo.conectividad, mundo.cambios).estado.value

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

        val estado = MapaViewModel(sinRed, mundo.conectividad, mundo.cambios).estado.value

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
        val vmSinRed = MapaViewModel(repo, mundo.conectividad, mundo.cambios)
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
        val vmSinRed = MapaViewModel(repo, mundo.conectividad, mundo.cambios)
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
        val vmSinRed = MapaViewModel(repo, mundo.conectividad, mundo.cambios)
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
        MapaViewModel(repo, mundo.conectividad, mundo.cambios)

        mundo.conectividad.conectada.value = false
        mundo.conectividad.conectada.value = true

        assertEquals(1, cargas)
    }

    // ------------------------------------------------------------------ La lista se mantiene al día

    @Test
    fun cuandoUnReporteLlegaAlServidorElNuevoIncidenteApareceSinPerderFiltrosNiVista() = runTest {
        val conSesion = Mundo()
        val mapa = MapaViewModel(conSesion.incidentes, conSesion.conectividad, conSesion.cambios)
        mapa.alternarCategoria("residuos")
        mapa.alternarLista()

        val creado = FakeReporteRepository(conSesion.demo).crear(reporteDeResiduos())
        assertTrue(mapa.estado.value.todos.none { it.id == creado.incidenteId }, "Aún no se avisó del cambio")

        conSesion.cambios.avisar()

        val estado = mapa.estado.value
        assertTrue(estado.visibles.any { it.id == creado.incidenteId })
        assertEquals(setOf("residuos"), estado.filtro.categorias)
        assertTrue(estado.verComoLista)
        assertEquals(false, estado.cargando)
    }

    @Test
    fun alVolverALaPestanaPideLaListaOtraVez() = runTest {
        val conSesion = Mundo()
        val mapa = MapaViewModel(conSesion.incidentes, conSesion.conectividad, conSesion.cambios)
        val creado = FakeReporteRepository(conSesion.demo).crear(reporteDeResiduos())

        mapa.alVolverALaPantalla()

        assertTrue(mapa.estado.value.todos.any { it.id == creado.incidenteId })
    }

    @Test
    fun alVolverALaPestanaNoPideOtraVezSiYaHayUnaCargaEnCurso() = runTest {
        var cargas = 0
        val respuesta = CompletableDeferred<ListaPublica>()
        val repo = object : IncidenteRepository by mundo.incidentes {
            override suspend fun listarConOrigen(): ListaPublica {
                cargas++
                return respuesta.await()
            }
        }
        val mapa = MapaViewModel(repo, mundo.conectividad, mundo.cambios)

        // La primera vez que la pestaña se ve, la carga del arranque sigue en curso: no se duplica.
        mapa.alVolverALaPantalla()
        respuesta.complete(mundo.incidentes.listarConOrigen())

        assertEquals(1, cargas)
        assertTrue(mapa.estado.value.todos.isNotEmpty())
    }

    @Test
    fun mientrasRecargaSigueMostrandoLoQueSeVeiaSinEsqueleto() = runTest {
        val respuesta = CompletableDeferred<ListaPublica>()
        var primera = true
        val repo = object : IncidenteRepository by mundo.incidentes {
            override suspend fun listarConOrigen(): ListaPublica =
                if (primera) mundo.incidentes.listarConOrigen().also { primera = false } else respuesta.await()
        }
        val mapa = MapaViewModel(repo, mundo.conectividad, mundo.cambios)
        val antes = mapa.estado.value.todos

        mapa.alVolverALaPantalla()

        assertEquals(false, mapa.estado.value.cargando)
        assertEquals(antes, mapa.estado.value.todos)
        respuesta.complete(mundo.incidentes.listarConOrigen())
    }

    @Test
    fun siLaRecargaFallaSeQuedaLoQueSeVeiaSinAvisoDeError() = runTest {
        var falla = false
        val repo = object : IncidenteRepository by mundo.incidentes {
            override suspend fun listarConOrigen(): ListaPublica =
                if (falla) throw ErrorCivika.Desconocido() else mundo.incidentes.listarConOrigen()
        }
        val mapa = MapaViewModel(repo, mundo.conectividad, mundo.cambios)
        val antes = mapa.estado.value.todos
        mapa.seleccionar(antes.first().id)

        falla = true
        mapa.alVolverALaPantalla()

        assertNull(mapa.estado.value.error)
        assertEquals(antes, mapa.estado.value.todos)
        assertEquals(antes.first().id, mapa.estado.value.seleccionado?.id)
    }

    @Test
    fun siLaRecargaSaleBienSeBorraElErrorAnterior() = runTest {
        var falla = true
        val repo = object : IncidenteRepository by mundo.incidentes {
            override suspend fun listarConOrigen(): ListaPublica =
                if (falla) throw ErrorCivika.Desconocido() else mundo.incidentes.listarConOrigen()
        }
        val mapa = MapaViewModel(repo, mundo.conectividad, mundo.cambios)
        assertIs<ErrorCivika.Desconocido>(mapa.estado.value.error)

        falla = false
        mapa.alVolverALaPantalla()

        assertNull(mapa.estado.value.error)
        assertTrue(mapa.estado.value.todos.isNotEmpty())
    }

    @Test
    fun unaRecargaSilenciosaNoEscondeElErrorDeUnReintentarEnCurso() = runTest {
        var respuesta = CompletableDeferred<ListaPublica>().apply { complete(mundo.incidentes.listarConOrigen()) }
        val repo = object : IncidenteRepository by mundo.incidentes {
            override suspend fun listarConOrigen(): ListaPublica = respuesta.await()
        }
        val mapa = MapaViewModel(repo, mundo.conectividad, mundo.cambios)

        // El ciudadano toca «Reintentar» y, mientras tanto, llega un aviso de cambios.
        respuesta = CompletableDeferred()
        mapa.cargar()
        mundo.cambios.avisar()
        respuesta.completeExceptionally(ErrorCivika.SinConexion())

        assertIs<ErrorCivika.SinConexion>(mapa.estado.value.error)
        assertEquals(false, mapa.estado.value.cargando)
    }

    private companion object {
        val GUARDADA_EN = Instant.parse("2026-12-01T15:00:00Z")
    }
}
