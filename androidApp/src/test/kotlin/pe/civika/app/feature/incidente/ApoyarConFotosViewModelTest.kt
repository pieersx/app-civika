package pe.civika.app.feature.incidente

import pe.civika.shared.domain.EstadoEnvio
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import pe.civika.app.Mundo
import pe.civika.app.PruebaViewModel
import pe.civika.app.device.AlmacenFotos
import pe.civika.shared.data.ColaReportesRepository
import pe.civika.shared.data.IncidenteRepository
import pe.civika.shared.domain.ErrorCivika
import pe.civika.shared.domain.ReportePendiente
import pe.civika.shared.domain.TipoEnvio
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Tablero `AgregarFotos`: apoyar un incidente sumando hasta 3 fotos (RF-07, `apoyar_incidente` con `p_fotos`). */
class ApoyarConFotosViewModelTest : PruebaViewModel() {

    private var contador = 0

    private fun crearVm(
        mundo: Mundo,
        incidenteId: String = BACHE,
        cola: ColaReportesRepository = mundo.cola,
        fotos: AlmacenFotos = mundo.fotos,
    ) = ApoyarConFotosViewModel(incidenteId, mundo.incidentes, cola, mundo.auth, fotos, nuevoId = { "apoyo-${++contador}" })

    @Test
    fun muestraElIncidenteQueSeApoya() = runTest {
        val estado = crearVm(Mundo()).estado.value

        assertEquals("Bache profundo en la pista", estado.incidente?.titulo)
        assertTrue(estado.fotos.isEmpty())
    }

    @Test
    fun conFotosEncolaUnApoyoConEllasParaQueSalgaAunqueNoHayaSenal() = runTest {
        val mundo = Mundo()
        val vm = crearVm(mundo)
        vm.agregarFoto("content://galeria/1")
        vm.agregarFoto("content://galeria/2")

        vm.apoyar()

        val envio = mundo.cola.todos().single()
        assertEquals(TipoEnvio.APOYO, envio.tipo)
        assertEquals(BACHE, envio.incidenteId)
        assertEquals(2, envio.fotos.size)
        assertEquals("Bache profundo en la pista", envio.descripcion)
        assertTrue(vm.estado.value.listo)
    }

    @Test
    fun alReiniciarTrasUnApoyoConFotosSeConservaElIdParaNoDuplicarElApoyo() = runTest {
        val mundo = Mundo()
        val vm = crearVm(mundo)
        vm.agregarFoto("content://galeria/1")
        vm.apoyar()
        assertTrue(vm.estado.value.listo)

        vm.reiniciar()

        val e = vm.estado.value
        assertFalse(e.listo)
        assertTrue(e.fotos.isEmpty())
        assertEquals("Bache profundo en la pista", e.incidente?.titulo) // el incidente ya cargado se conserva
        // Sin señal el detalle todavía no muestra el apoyo: un segundo intento reemplaza al primero en la cola.
        vm.agregarFoto("content://galeria/2")
        vm.apoyar()
        assertEquals(listOf("apoyo-1"), mundo.cola.todos().map { it.clienteId })
    }

    @Test
    fun siElApoyoConFotosYaSeEnvioAlReiniciarVaOtroIdParaNoChocarConElServidor() = runTest {
        val mundo = Mundo()
        val vm = crearVm(mundo)
        vm.agregarFoto("content://galeria/1")
        vm.apoyar()
        // La cola ya lo mandó: reutilizar «apoyo-1» chocaría con el `unique (usuario_id, cliente_id)` del servidor.
        mundo.cola.actualizar("apoyo-1") { it.copy(estado = EstadoEnvio.ENVIADO) }

        vm.reiniciar()
        vm.agregarFoto("content://galeria/2")
        vm.apoyar()

        assertEquals(listOf("apoyo-1", "apoyo-2"), mundo.cola.todos().map { it.clienteId }.sorted())
    }

    @Test
    fun alReiniciarTrasUnApoyoSinFotosEmpiezaOtroEnvio() = runTest {
        val mundo = Mundo()
        val vm = crearVm(mundo)
        vm.apoyar()

        vm.reiniciar()
        vm.agregarFoto("content://galeria/1")
        vm.apoyar()

        assertEquals(listOf("apoyo-2"), mundo.cola.todos().map { it.clienteId })
    }

    @Test
    fun cerrarMientrasSeGuardaUnaFotoNoLaDejaEnElEstadoYLaSiguienteVaAOtraCarpeta() = runTest {
        val mundo = Mundo()
        val guardadoLento = CompletableDeferred<Unit>()
        val almacen = object : AlmacenFotos by mundo.fotos {
            override suspend fun guardar(origen: String, clienteId: String): String? {
                guardadoLento.await()
                return mundo.fotos.guardar(origen, clienteId)
            }
        }
        val vm = crearVm(mundo, fotos = almacen)
        vm.agregarFoto("content://galeria/1")

        vm.descartar()
        guardadoLento.complete(Unit)

        assertTrue(vm.estado.value.fotos.isEmpty())
        assertFalse(vm.estado.value.procesandoFoto)
        vm.agregarFoto("content://galeria/2")
        assertTrue(vm.estado.value.fotos.single().contains("apoyo-2"))
    }

    @Test
    fun conFotosElApoyoQuedaMarcadoComoConFotos() = runTest {
        val vm = crearVm(Mundo())
        vm.agregarFoto("content://galeria/1")

        vm.apoyar()

        assertTrue(vm.estado.value.conFotos)
    }

    @Test
    fun sinFotosApoyaDirectamente() = runTest {
        val mundo = Mundo()
        val vm = crearVm(mundo)

        vm.apoyar()

        assertTrue(mundo.cola.todos().isEmpty())
        assertTrue(mundo.incidentes.detalle(BACHE)!!.yoApoyo)
        assertTrue(vm.estado.value.listo)
    }

    @Test
    fun noSeAgreganMasDeTresFotosYSePuedeQuitarUna() = runTest {
        val vm = crearVm(Mundo())
        repeat(4) { vm.agregarFoto("content://galeria/$it") }
        assertEquals(3, vm.estado.value.fotos.size)
        assertFalse(vm.estado.value.puedeAgregarFotos)

        vm.quitarFoto(vm.estado.value.fotos.first())

        assertEquals(2, vm.estado.value.fotos.size)
    }

    @Test
    fun variasFotosDeLaGaleriaSeAgreganTodasAunqueGuardarlasTarde() = runTest {
        val mundo = Mundo()
        val guardadoLento = CompletableDeferred<Unit>()
        val almacen = object : AlmacenFotos by mundo.fotos {
            override suspend fun guardar(origen: String, clienteId: String): String? {
                guardadoLento.await()
                return mundo.fotos.guardar(origen, clienteId)
            }
        }
        val vm = crearVm(mundo, fotos = almacen)

        vm.agregarFotos(listOf("content://galeria/1", "content://galeria/2", "content://galeria/3"))
        assertTrue(vm.estado.value.procesandoFoto)
        guardadoLento.complete(Unit)

        assertEquals(3, vm.estado.value.fotos.size)
        assertFalse(vm.estado.value.procesandoFoto)
    }

    @Test
    fun mientrasSeEnviaNoSeQuitanFotosNiSeBorranAlSalir() = runTest {
        val mundo = Mundo()
        val encolarLento = CompletableDeferred<Unit>()
        val cola = object : ColaReportesRepository by mundo.cola {
            override suspend fun encolar(reporte: ReportePendiente) {
                encolarLento.await()
                mundo.cola.encolar(reporte)
            }
        }
        val vm = crearVm(mundo, cola = cola)
        vm.agregarFotos(listOf("content://galeria/1", "content://galeria/2"))
        val fotos = vm.estado.value.fotos

        vm.apoyar()
        vm.quitarFoto(fotos.first())
        vm.descartar()
        encolarLento.complete(Unit)

        assertEquals(fotos, mundo.cola.todos().single().fotos)
        assertTrue(mundo.fotos.guardadas.containsAll(fotos))
        assertTrue(vm.estado.value.listo)
    }

    @Test
    fun siLaFotoNoSePuedeProcesarSeAvisa() = runTest {
        val mundo = Mundo()
        mundo.fotos.fallar = true
        val vm = crearVm(mundo)

        vm.agregarFoto("content://galeria/rota")

        assertTrue(vm.estado.value.errorFoto)
        assertTrue(vm.estado.value.fotos.isEmpty())
    }

    @Test
    fun sinSesionNoApoyaYPideIniciarSesionUnaVezPorIntento() = runTest {
        val mundo = Mundo(sesion = false)
        val vm = crearVm(mundo)

        vm.apoyar()

        vm.requiereSesion.first()
        assertNull(vm.estado.value.error)
        assertFalse(vm.estado.value.listo)
        assertFalse(vm.estado.value.enviando)
    }

    @Test
    fun siLaSesionVencioAlApoyarPideIniciarSesionEnVezDeMostrarUnError() = runTest {
        val mundo = Mundo()
        val vencida = object : IncidenteRepository by mundo.incidentes {
            override suspend fun apoyar(clienteId: String, incidenteId: String, fotos: List<String>) =
                throw ErrorCivika.SesionRequerida()
        }
        val vm = ApoyarConFotosViewModel(BACHE, vencida, mundo.cola, mundo.auth, mundo.fotos, nuevoId = { "apoyo-1" })

        vm.apoyar()

        vm.requiereSesion.first()
        assertNull(vm.estado.value.error)
        assertFalse(vm.estado.value.enviando)
    }

    @Test
    fun otroErrorAlApoyarSeMuestraYSePuedeReintentar() = runTest {
        val mundo = Mundo()
        var conRed = false
        val red = object : IncidenteRepository by mundo.incidentes {
            override suspend fun apoyar(clienteId: String, incidenteId: String, fotos: List<String>) =
                if (conRed) mundo.incidentes.apoyar(clienteId, incidenteId, fotos) else throw ErrorCivika.SinConexion()
        }
        val vm = ApoyarConFotosViewModel(BACHE, red, mundo.cola, mundo.auth, mundo.fotos, nuevoId = { "apoyo-1" })

        vm.apoyar()
        assertIs<ErrorCivika.SinConexion>(vm.estado.value.error)

        conRed = true
        vm.apoyar()

        assertTrue(vm.estado.value.listo)
    }

    @Test
    fun salirSinApoyarBorraLasFotosGuardadas() = runTest {
        val mundo = Mundo()
        val vm = crearVm(mundo)
        vm.agregarFoto("content://galeria/1")

        vm.descartar()

        assertTrue(mundo.fotos.guardadas.isEmpty())
        assertNull(mundo.cola.todos().firstOrNull())
    }

    private companion object {
        const val BACHE = "demo-124"
    }
}
