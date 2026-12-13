package pe.civika.app.feature.home

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import pe.civika.app.Mundo
import pe.civika.app.PruebaViewModel
import pe.civika.app.RepoConPortadas
import pe.civika.app.ui.components.urlDe
import pe.civika.app.device.UbicacionObtenida
import pe.civika.app.reporteDeResiduos
import pe.civika.shared.data.FakeReporteRepository
import pe.civika.shared.data.IncidenteRepository
import pe.civika.shared.domain.CategoriasPiloto
import pe.civika.shared.domain.Coordenada
import pe.civika.shared.domain.ErrorCivika
import pe.civika.shared.domain.Estado
import pe.civika.shared.domain.ListaPublica
import pe.civika.shared.domain.MiIncidente
import pe.civika.shared.domain.Relacion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class HomeViewModelTest : PruebaViewModel() {

    @Test
    fun conSesionMuestraSaludoYNoLeidas() = runTest {
        val listo = assertIs<HomeUiState.Listo>(crear(Mundo()).estado.value)

        assertEquals("Ana Pérez", listo.nombre)
        assertEquals(2, listo.noLeidas)
    }

    @Test
    fun cercaDeTiVaDelMasProximoAlMasLejanoDesdeDondeEstaElCiudadanoYSinCerrados() = runTest {
        val mundo = Mundo()
        mundo.ubicacion.resultado = UbicacionObtenida(BACHE.latitud, BACHE.longitud, simulada = false)

        val listo = assertIs<HomeUiState.Listo>(crear(mundo).estado.value)

        assertEquals("Bache profundo en la pista", listo.cercanos.first().incidente.titulo)
        assertEquals(listo.cercanos.sortedBy { it.distanciaM }, listo.cercanos)
        assertTrue(listo.cercanos.none { it.incidente.estado == Estado.RESUELTO || it.incidente.estado == Estado.RECHAZADO })
        assertEquals("Alrededores de la Ciudad Universitaria", listo.zona)
    }

    @Test
    fun sinUbicacionCercaDeTiSeMideDesdeElCentroDeLaZonaPiloto() = runTest {
        val mundo = Mundo()
        mundo.ubicacion.resultado = null

        val listo = assertIs<HomeUiState.Listo>(crear(mundo).estado.value)

        assertEquals("Vereda sin rampa en el cruce", listo.cercanos.first().incidente.titulo)
        assertEquals("Ciudad Universitaria UNMSM", listo.zona)
    }

    @Test
    fun elegirUnaCategoriaDejaSoloEsaYTodosLasVuelveAMostrar() = runTest {
        val vm = crear(Mundo())
        val todos = assertIs<HomeUiState.Listo>(vm.estado.value).cercanos

        vm.elegirCategoria(CategoriasPiloto.RESIDUOS.id)

        val listo = assertIs<HomeUiState.Listo>(vm.estado.value)
        assertEquals(CategoriasPiloto.RESIDUOS.id, listo.filtro)
        assertTrue(listo.cercanos.isNotEmpty())
        assertTrue(listo.cercanos.all { it.incidente.categoria.id == CategoriasPiloto.RESIDUOS.id })
        assertEquals(CategoriasPiloto.todas, listo.categorias)

        vm.elegirCategoria(null)

        assertEquals(todos, assertIs<HomeUiState.Listo>(vm.estado.value).cercanos)
    }

    @Test
    fun tuReporteEnCursoEsElPropioMasRecienteQueSigueAbierto() = runTest {
        val mundo = Mundo()
        val bache = mundo.incidentes.listar().first { it.titulo == "Bache profundo en la pista" }
        val conReportePropio = object : IncidenteRepository by mundo.incidentes {
            override suspend fun misIncidentes() = listOf(MiIncidente(bache, Relacion.AUTOR, bache.creadoEn))
        }

        val listo = assertIs<HomeUiState.Listo>(crear(mundo, conReportePropio).estado.value)

        assertEquals(bache, listo.enCurso)
    }

    @Test
    fun sinReportesPropiosAbiertosNoSeMuestraTuReporteEnCurso() = runTest {
        // En los datos de ejemplo, el único reporte propio ya está resuelto.
        val listo = assertIs<HomeUiState.Listo>(crear(Mundo()).estado.value)

        assertNull(listo.enCurso)
    }

    @Test
    fun siFallaLeerTusReportesLaPantallaSeMuestraIgual() = runTest {
        val mundo = Mundo()
        val sinMisReportes = object : IncidenteRepository by mundo.incidentes {
            override suspend fun misIncidentes(): List<MiIncidente> = throw ErrorCivika.SinConexion()
        }

        val listo = assertIs<HomeUiState.Listo>(crear(mundo, sinMisReportes).estado.value)

        assertNull(listo.enCurso)
        assertTrue(listo.cercanos.isNotEmpty())
    }

    @Test
    fun sinSesionSePuedeExplorarConSaludoGenericoYSinContador() = runTest {
        val listo = assertIs<HomeUiState.Listo>(crear(Mundo(sesion = false)).estado.value)

        assertNull(listo.nombre)
        assertEquals(0, listo.noLeidas)
        assertNull(listo.enCurso)
        assertTrue(listo.cercanos.isNotEmpty())
    }

    @Test
    fun sinRedNiListaGuardadaMuestraElErrorEnVezDeUnaListaVacia() = runTest {
        val mundo = Mundo()
        val sinRed = object : IncidenteRepository by mundo.incidentes {
            override suspend fun listarConOrigen(): ListaPublica = throw ErrorCivika.SinConexion()
        }

        val estado = crear(mundo, sinRed).estado.value

        assertIs<ErrorCivika.SinConexion>(assertIs<HomeUiState.Error>(estado).error)
    }

    @Test
    fun conRedLosDatosNoVienenDeLaCopia() = runTest {
        val listo = assertIs<HomeUiState.Listo>(crear(Mundo()).estado.value)

        assertNull(listo.guardadaEn)
    }

    @Test
    fun sinRedMuestraLaUltimaListaGuardadaYDeCuandoEs() = runTest {
        val mundo = Mundo()
        val guardada = mundo.incidentes.listar()
        val sinRed = object : IncidenteRepository by mundo.incidentes {
            override suspend fun listarConOrigen() = ListaPublica(guardada, GUARDADA_EN)
            override suspend fun misIncidentes() = throw ErrorCivika.SinConexion()
        }

        val listo = assertIs<HomeUiState.Listo>(crear(mundo, sinRed).estado.value)

        assertEquals(GUARDADA_EN, listo.guardadaEn)
        assertTrue(listo.cercanos.any { it.incidente.titulo == "Bache profundo en la pista" })
    }

    @Test
    fun alVolverLaRedRefrescarReemplazaLaListaYQuitaElAviso() = runTest {
        val mundo = Mundo()
        var conRed = false
        val repo = object : IncidenteRepository by mundo.incidentes {
            override suspend fun listarConOrigen() =
                if (conRed) mundo.incidentes.listarConOrigen() else ListaPublica(emptyList(), GUARDADA_EN)
        }
        val vm = crear(mundo, repo)
        assertEquals(GUARDADA_EN, assertIs<HomeUiState.Listo>(vm.estado.value).guardadaEn)

        conRed = true
        vm.refrescar()

        val listo = assertIs<HomeUiState.Listo>(vm.estado.value)
        assertNull(listo.guardadaEn)
        assertTrue(listo.cercanos.isNotEmpty())
    }

    @Test
    fun siMuestraLaCopiaAlVolverLaRedRecargaSolaYReemplazaLaLista() = runTest {
        val mundo = Mundo()
        mundo.conectividad.conectada.value = false
        var conRed = false
        val repo = object : IncidenteRepository by mundo.incidentes {
            override suspend fun listarConOrigen() =
                if (conRed) mundo.incidentes.listarConOrigen() else ListaPublica(emptyList(), GUARDADA_EN)
        }
        val vm = crear(mundo, repo)
        assertEquals(GUARDADA_EN, assertIs<HomeUiState.Listo>(vm.estado.value).guardadaEn)

        conRed = true
        mundo.conectividad.conectada.value = true

        val listo = assertIs<HomeUiState.Listo>(vm.estado.value)
        assertNull(listo.guardadaEn)
        assertTrue(listo.cercanos.isNotEmpty())
    }

    @Test
    fun siLaRedVuelveMientrasCargaSinSenalLaRespuestaViejaNoTapaLaNueva() = runTest {
        val mundo = Mundo()
        mundo.conectividad.conectada.value = false
        val sinRed = CompletableDeferred<ListaPublica>()
        var conRed = false
        val repo = object : IncidenteRepository by mundo.incidentes {
            override suspend fun listarConOrigen() = if (conRed) mundo.incidentes.listarConOrigen() else sinRed.await()
        }
        val vm = crear(mundo, repo)
        assertIs<HomeUiState.Cargando>(vm.estado.value)

        conRed = true
        mundo.conectividad.conectada.value = true
        sinRed.complete(ListaPublica(emptyList(), GUARDADA_EN)) // la carga sin señal termina tarde, con la copia

        val listo = assertIs<HomeUiState.Listo>(vm.estado.value)
        assertNull(listo.guardadaEn)
        assertTrue(listo.cercanos.isNotEmpty())
    }

    @Test
    fun conLaListaDeLaRedNoRecargaCuandoLaSenalVaYViene() = runTest {
        val mundo = Mundo()
        var cargas = 0
        val repo = object : IncidenteRepository by mundo.incidentes {
            override suspend fun listarConOrigen() = mundo.incidentes.listarConOrigen().also { cargas++ }
        }
        crear(mundo, repo)

        mundo.conectividad.conectada.value = false
        mundo.conectividad.conectada.value = true

        assertEquals(1, cargas)
    }

    @Test
    fun refrescarVuelveALeerLosDatosYBajaElIndicador() = runTest {
        val mundo = Mundo()
        val vm = crear(mundo)
        mundo.notificaciones.marcarTodasLeidas()

        vm.refrescar()

        val listo = assertIs<HomeUiState.Listo>(vm.estado.value)
        assertEquals(0, listo.noLeidas)
        assertEquals(false, listo.refrescando)
    }

    @Test
    fun lasMiniaturasSeFirmanEnUnSoloLoteConLasRutasDeLaLista() = runTest {
        val mundo = Mundo()
        val repo = RepoConPortadas(mundo.demo, sinFoto = setOf("demo-124"))

        val listo = assertIs<HomeUiState.Listo>(crear(mundo, repo).estado.value)

        val rutas = listo.incidentes.mapNotNull { it.fotoPortada }
        assertEquals(1, repo.lotes.size)
        assertEquals(rutas.toSet(), repo.lotes.single().toSet())
        val conFoto = listo.incidentes.first { it.fotoPortada != null }
        assertEquals("https://firmada/${conFoto.fotoPortada}", listo.portadas.urlDe(conFoto))
        assertNull(listo.portadas.urlDe(listo.incidentes.first { it.id == "demo-124" }))
    }

    @Test
    fun laListaSeMuestraSinEsperarALasMiniaturas() = runTest {
        val mundo = Mundo()
        val repo = RepoConPortadas(mundo.demo)
        val firma = CompletableDeferred<Unit>()
        val lento = object : IncidenteRepository by repo {
            override suspend fun urlsDePortadas(rutas: Collection<String>): Map<String, String> {
                firma.await()
                return repo.urlsDePortadas(rutas)
            }
        }
        val vm = crear(mundo, lento)

        val antes = assertIs<HomeUiState.Listo>(vm.estado.value)
        assertTrue(antes.incidentes.isNotEmpty())
        assertTrue(antes.portadas.isEmpty())

        firma.complete(Unit)

        assertTrue(assertIs<HomeUiState.Listo>(vm.estado.value).portadas.isNotEmpty())
    }

    @Test
    fun alRefrescarLasMiniaturasNoSeVuelvenAFirmarNiParpadean() = runTest {
        val mundo = Mundo()
        val repo = RepoConPortadas(mundo.demo)
        val vm = crear(mundo, repo)
        val antes = assertIs<HomeUiState.Listo>(vm.estado.value).portadas

        vm.refrescar()

        assertEquals(antes, assertIs<HomeUiState.Listo>(vm.estado.value).portadas)
        // El segundo pedido lo responde la memoria del repositorio: no hay un segundo lote.
        assertEquals(1, repo.lotes.size)
    }

    // ------------------------------------------------------------------ La lista se mantiene al día

    @Test
    fun cuandoUnReporteLlegaAlServidorInicioSeActualizaSinPerderElFiltro() = runTest {
        val mundo = Mundo()
        val vm = crear(mundo)
        vm.elegirCategoria(CategoriasPiloto.RESIDUOS.id)
        val creado = FakeReporteRepository(mundo.demo).crear(reporteDeResiduos())

        mundo.cambios.avisar()

        val listo = assertIs<HomeUiState.Listo>(vm.estado.value)
        assertTrue(listo.incidentes.any { it.id == creado.incidenteId })
        assertEquals(CategoriasPiloto.RESIDUOS.id, listo.filtro)
        // Es el reporte propio más reciente y sigue abierto.
        assertEquals(creado.incidenteId, listo.enCurso?.id)
        assertEquals(false, listo.refrescando)
    }

    @Test
    fun alVolverAInicioSeRecargaSinIndicadorYSiFallaSeQuedaLoQueSeVeia() = runTest {
        val mundo = Mundo()
        var falla = false
        val repo = object : IncidenteRepository by mundo.incidentes {
            override suspend fun listarConOrigen(): ListaPublica =
                if (falla) throw ErrorCivika.SinConexion() else mundo.incidentes.listarConOrigen()
        }
        val vm = crear(mundo, repo)
        val antes = assertIs<HomeUiState.Listo>(vm.estado.value)

        falla = true
        vm.alVolverALaPantalla()

        assertEquals(antes, vm.estado.value)
    }

    private fun crear(mundo: Mundo, incidentes: IncidenteRepository = mundo.incidentes) =
        HomeViewModel(incidentes, mundo.notificaciones, mundo.auth, mundo.conectividad, mundo.ubicacion, mundo.cambios)

    private companion object {
        val GUARDADA_EN = Instant.parse("2026-12-01T15:00:00Z")

        /** Coordenadas de «Bache profundo en la pista» en los datos de ejemplo. */
        val BACHE = Coordenada(-12.0512, -77.0853)
    }
}
