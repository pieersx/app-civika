package pe.civika.app.feature.home

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import pe.civika.app.Mundo
import pe.civika.app.PruebaViewModel
import pe.civika.shared.data.IncidenteRepository
import pe.civika.shared.domain.ErrorCivika
import pe.civika.shared.domain.Estado
import pe.civika.shared.domain.ListaPublica
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class HomeViewModelTest : PruebaViewModel() {

    @Test
    fun conSesionMuestraSaludoResumenYNoLeidas() = runTest {
        val mundo = Mundo()

        val listo = assertIs<HomeUiState.Listo>(
            HomeViewModel(mundo.incidentes, mundo.notificaciones, mundo.auth, mundo.conectividad).estado.value,
        )

        assertEquals("Ana Pérez", listo.nombre)
        assertEquals(2, listo.noLeidas)
        assertTrue(listo.resumen!!.abiertos > 0)
    }

    @Test
    fun losPrioritariosSalenDeMayorAMenorSegunLaFormulaYSinCerrados() = runTest {
        val mundo = Mundo()

        val listo = assertIs<HomeUiState.Listo>(
            HomeViewModel(mundo.incidentes, mundo.notificaciones, mundo.auth, mundo.conectividad).estado.value,
        )

        assertEquals(listo.prioritarios.sortedByDescending { it.prioridad }, listo.prioritarios)
        assertTrue(listo.prioritarios.none { it.estado == Estado.RESUELTO || it.estado == Estado.RECHAZADO })
    }

    @Test
    fun sinSesionSePuedeExplorarConSaludoGenericoYSinContador() = runTest {
        val mundo = Mundo(sesion = false)

        val listo = assertIs<HomeUiState.Listo>(
            HomeViewModel(mundo.incidentes, mundo.notificaciones, mundo.auth, mundo.conectividad).estado.value,
        )

        assertNull(listo.nombre)
        assertEquals(0, listo.noLeidas)
        assertTrue(listo.prioritarios.isNotEmpty())
    }

    @Test
    fun sinRedNiListaGuardadaMuestraElErrorEnVezDeUnaListaVacia() = runTest {
        val mundo = Mundo()
        val sinRed = object : IncidenteRepository by mundo.incidentes {
            override suspend fun listarConOrigen(): ListaPublica = throw ErrorCivika.SinConexion()
        }

        val estado = HomeViewModel(sinRed, mundo.notificaciones, mundo.auth, mundo.conectividad).estado.value

        assertIs<ErrorCivika.SinConexion>(assertIs<HomeUiState.Error>(estado).error)
    }

    @Test
    fun conRedLosDatosNoVienenDeLaCopia() = runTest {
        val mundo = Mundo()

        val listo = assertIs<HomeUiState.Listo>(HomeViewModel(mundo.incidentes, mundo.notificaciones, mundo.auth, mundo.conectividad).estado.value)

        assertNull(listo.guardadaEn)
    }

    @Test
    fun sinRedMuestraLaUltimaListaGuardadaYDeCuandoEs() = runTest {
        val mundo = Mundo()
        val guardada = mundo.incidentes.listar()
        val sinRed = object : IncidenteRepository by mundo.incidentes {
            override suspend fun listarConOrigen() = ListaPublica(guardada, GUARDADA_EN)
            override suspend fun resumen() = throw ErrorCivika.SinConexion()
        }

        val listo = assertIs<HomeUiState.Listo>(HomeViewModel(sinRed, mundo.notificaciones, mundo.auth, mundo.conectividad).estado.value)

        assertEquals(GUARDADA_EN, listo.guardadaEn)
        assertTrue(listo.prioritarios.any { it.titulo == "Bache profundo en la pista" })
    }

    @Test
    fun alVolverLaRedRefrescarReemplazaLaListaYQuitaElAviso() = runTest {
        val mundo = Mundo()
        var conRed = false
        val repo = object : IncidenteRepository by mundo.incidentes {
            override suspend fun listarConOrigen() =
                if (conRed) mundo.incidentes.listarConOrigen() else ListaPublica(emptyList(), GUARDADA_EN)
        }
        val vm = HomeViewModel(repo, mundo.notificaciones, mundo.auth, mundo.conectividad)
        assertEquals(GUARDADA_EN, assertIs<HomeUiState.Listo>(vm.estado.value).guardadaEn)

        conRed = true
        vm.refrescar()

        val listo = assertIs<HomeUiState.Listo>(vm.estado.value)
        assertNull(listo.guardadaEn)
        assertTrue(listo.prioritarios.isNotEmpty())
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
        val vm = HomeViewModel(repo, mundo.notificaciones, mundo.auth, mundo.conectividad)
        assertEquals(GUARDADA_EN, assertIs<HomeUiState.Listo>(vm.estado.value).guardadaEn)

        conRed = true
        mundo.conectividad.conectada.value = true

        val listo = assertIs<HomeUiState.Listo>(vm.estado.value)
        assertNull(listo.guardadaEn)
        assertTrue(listo.prioritarios.isNotEmpty())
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
        val vm = HomeViewModel(repo, mundo.notificaciones, mundo.auth, mundo.conectividad)
        assertIs<HomeUiState.Cargando>(vm.estado.value)

        conRed = true
        mundo.conectividad.conectada.value = true
        sinRed.complete(ListaPublica(emptyList(), GUARDADA_EN)) // la carga sin señal termina tarde, con la copia

        val listo = assertIs<HomeUiState.Listo>(vm.estado.value)
        assertNull(listo.guardadaEn)
        assertTrue(listo.prioritarios.isNotEmpty())
    }

    @Test
    fun conLaListaDeLaRedNoRecargaCuandoLaSenalVaYViene() = runTest {
        val mundo = Mundo()
        var cargas = 0
        val repo = object : IncidenteRepository by mundo.incidentes {
            override suspend fun listarConOrigen() = mundo.incidentes.listarConOrigen().also { cargas++ }
        }
        HomeViewModel(repo, mundo.notificaciones, mundo.auth, mundo.conectividad)

        mundo.conectividad.conectada.value = false
        mundo.conectividad.conectada.value = true

        assertEquals(1, cargas)
    }

    @Test
    fun siSoloFallaElResumenLaPantallaSeMuestraIgual() = runTest {
        val mundo = Mundo()
        val sinResumen = object : IncidenteRepository by mundo.incidentes {
            override suspend fun resumen() = throw ErrorCivika.SinConexion()
        }

        val listo = assertIs<HomeUiState.Listo>(HomeViewModel(sinResumen, mundo.notificaciones, mundo.auth, mundo.conectividad).estado.value)

        assertNull(listo.resumen)
    }

    @Test
    fun refrescarVuelveALeerLosDatosYBajaElIndicador() = runTest {
        val mundo = Mundo()
        val vm = HomeViewModel(mundo.incidentes, mundo.notificaciones, mundo.auth, mundo.conectividad)
        mundo.notificaciones.marcarTodasLeidas()

        vm.refrescar()

        val listo = assertIs<HomeUiState.Listo>(vm.estado.value)
        assertEquals(0, listo.noLeidas)
        assertEquals(false, listo.refrescando)
    }

    private companion object {
        val GUARDADA_EN = Instant.parse("2026-12-01T15:00:00Z")
    }
}
