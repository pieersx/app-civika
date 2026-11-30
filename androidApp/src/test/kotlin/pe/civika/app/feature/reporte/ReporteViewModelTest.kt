package pe.civika.app.feature.reporte

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import pe.civika.app.FakeUbicacion
import pe.civika.app.FlagsApp
import pe.civika.app.Mundo
import pe.civika.app.PruebaViewModel
import pe.civika.app.device.ClasificadorImagen
import pe.civika.app.device.UbicacionObtenida
import pe.civika.shared.data.ColaReportesRepository
import pe.civika.shared.data.IncidenteRepository
import pe.civika.shared.domain.CategoriasPiloto
import pe.civika.shared.domain.ErrorCivika
import pe.civika.shared.domain.EstadoEnvio
import pe.civika.shared.domain.EtiquetaImagen
import pe.civika.shared.domain.PosibleDuplicado
import pe.civika.shared.domain.ReportePendiente
import pe.civika.shared.domain.SugerenciaCategoria
import pe.civika.shared.domain.SugerenciaRegistrada
import pe.civika.shared.domain.TipoEnvio
import pe.civika.shared.domain.ZonaPiloto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReporteViewModelTest : PruebaViewModel() {

    private val mundo = Mundo()
    private val ubicacion = FakeUbicacion(UbicacionObtenida(ZonaPiloto.centro.latitud, ZonaPiloto.centro.longitud, simulada = false))
    private val manejador = SavedStateHandle()
    private var contador = 0

    private fun crearVm(
        handle: SavedStateHandle = manejador,
        mundo: Mundo = this.mundo,
        incidentes: IncidenteRepository = mundo.incidentes,
        sugerenciaActiva: Boolean = true,
    ) = ReporteViewModel(
        estadoGuardado = handle,
        incidentes = incidentes,
        cola = mundo.cola,
        auth = mundo.auth,
        fotos = mundo.fotos,
        ubicacion = ubicacion,
        clasificador = mundo.clasificador,
        flags = FlagsApp(sugerenciaCategoria = sugerenciaActiva),
        nuevoId = { "cliente-${++contador}" },
    )

    private val descripcionValida = "Bache profundo frente a la puerta 3"

    private fun ReporteViewModel.hastaCategoria() {
        agregarFoto("content://foto/1")
        siguiente()
        ubicarme()
        siguiente()
    }

    @Test
    fun empiezaEnElPrimerPasoSinPoderContinuar() = runTest {
        val vm = crearVm()

        assertEquals(PasoReporte.FOTO, vm.estado.value.paso)
        assertFalse(vm.estado.value.puedeContinuar)
        assertEquals(0.2f, vm.estado.value.progreso)
    }

    @Test
    fun sinFotoNoSePasaALaUbicacion() = runTest {
        val vm = crearVm()

        vm.siguiente()

        assertEquals(PasoReporte.FOTO, vm.estado.value.paso)
    }

    @Test
    fun noSeAceptanMasDeTresFotosYSePuedeQuitarUna() = runTest {
        val vm = crearVm()

        repeat(5) { vm.agregarFoto("content://foto/$it") }
        assertEquals(3, vm.estado.value.fotos.size)
        assertFalse(vm.estado.value.puedeAgregarFotos)

        vm.quitarFoto(vm.estado.value.fotos.first())
        assertEquals(2, vm.estado.value.fotos.size)
        assertEquals(2, mundo.fotos.guardadas.size)
    }

    @Test
    fun siLaFotoNoSePuedeProcesarSeAvisaYNoSeAgrega() = runTest {
        mundo.fotos.fallar = true
        val vm = crearVm()

        vm.agregarFoto("content://foto/1")

        assertTrue(vm.estado.value.errorFoto)
        assertTrue(vm.estado.value.fotos.isEmpty())
        assertFalse(vm.estado.value.procesandoFoto)
    }

    @Test
    fun laUbicacionDebeEstarDentroDeLaZonaPiloto() = runTest {
        val vm = crearVm()
        vm.agregarFoto("content://foto/1")
        vm.siguiente()

        vm.moverPunto(-12.0464, -77.0428) // Plaza de Armas: fuera del piloto
        assertTrue(vm.estado.value.fueraDeZona)
        vm.siguiente()
        assertEquals(PasoReporte.UBICACION, vm.estado.value.paso)

        vm.moverPunto(ZonaPiloto.centro.latitud, ZonaPiloto.centro.longitud)
        vm.siguiente()
        assertEquals(PasoReporte.CATEGORIA, vm.estado.value.paso)
    }

    @Test
    fun siNoHayGpsSeAvisaYElMapaArrancaEnElCentroDeLaZona() = runTest {
        ubicacion.resultado = null
        val vm = crearVm()

        vm.ubicarme()

        assertTrue(vm.estado.value.ubicacionNoDisponible)
        assertNull(vm.estado.value.latitud)
        assertEquals(ZonaPiloto.centro, vm.centroInicial())
    }

    @Test
    fun laUbicacionSimuladaSeMarcaYNoSeBorraAlAjustarElPunto() = runTest {
        ubicacion.resultado = UbicacionObtenida(ZonaPiloto.centro.latitud, ZonaPiloto.centro.longitud, simulada = true)
        val vm = crearVm()

        vm.ubicarme()
        vm.moverPunto(-12.0580, -77.0850)

        assertTrue(vm.estado.value.ubicacionSimulada)
    }

    @Test
    fun enElPaso3ContinuarSeHabilitaSoloAlElegirUnaCategoria() = runTest {
        val vm = crearVm()
        vm.hastaCategoria()
        assertFalse(vm.estado.value.puedeContinuar)

        vm.cambiarCategoria(CategoriasPiloto.RESIDUOS.id)

        assertTrue(vm.estado.value.puedeContinuar)
    }

    @Test
    fun cambiarDesdeElResumenDelPaso3VuelveALaUbicacionConservandoLaCategoria() = runTest {
        val vm = crearVm()
        vm.hastaCategoria()
        vm.cambiarCategoria(CategoriasPiloto.RESIDUOS.id)

        vm.atras()

        assertEquals(PasoReporte.UBICACION, vm.estado.value.paso)
        assertEquals(CategoriasPiloto.RESIDUOS.id, vm.estado.value.categoriaId)
    }

    @Test
    fun laDescripcionCortaOSinCategoriaNoDejaContinuar() = runTest {
        val vm = crearVm()
        vm.hastaCategoria()
        assertEquals(PasoReporte.CATEGORIA, vm.estado.value.paso)

        vm.cambiarCategoria(CategoriasPiloto.VIAL.id)
        vm.cambiarDescripcion("bache")
        vm.siguiente()

        assertEquals(PasoReporte.CATEGORIA, vm.estado.value.paso)
        assertTrue(vm.estado.value.intentoCategoria)
    }

    @Test
    fun sinIncidentesParecidosElReporteSaleSoloYQuedaEnLaCola() = runTest {
        val vm = crearVm()
        vm.hastaCategoria()
        // Una categoría sin incidentes en ese punto: residuos (radio de 30 m) no tiene ninguno en el centro del campus.
        vm.cambiarCategoria(CategoriasPiloto.RESIDUOS.id)
        vm.cambiarDescripcion(descripcionValida)

        vm.siguiente()

        assertEquals(PasoReporte.ENVIADO, vm.estado.value.paso)
        val envio = mundo.cola.todos().single()
        assertEquals(TipoEnvio.NUEVO, envio.tipo)
        assertEquals("cliente-1", envio.clienteId)
        assertEquals(mundo.usuario.id, envio.usuarioId)
        assertEquals(EstadoEnvio.PENDIENTE, envio.estado)
        assertEquals(1, envio.fotos.size)
        assertEquals(descripcionValida, envio.descripcion)
        assertNotNull(vm.estado.value.envio)
    }

    @Test
    fun conUnIncidenteCercanoPreguntaSiEsElMismoYApoyarLoEncolaConLasFotos() = runTest {
        val vm = crearVm()
        vm.agregarFoto("content://foto/1")
        vm.siguiente()
        vm.moverPunto(-12.05121, -77.08531) // a metros del bache CVK-000124
        vm.siguiente()
        vm.cambiarCategoria(CategoriasPiloto.VIAL.id)
        vm.cambiarDescripcion(descripcionValida)
        vm.siguiente()

        assertEquals(PasoReporte.DUPLICADOS, vm.estado.value.paso)
        val parecido = vm.estado.value.duplicados.single()
        assertEquals("CVK-000124", parecido.codigo)

        vm.apoyar(parecido)

        val envio = mundo.cola.todos().single()
        assertEquals(TipoEnvio.APOYO, envio.tipo)
        assertEquals("demo-124", envio.incidenteId)
        assertEquals(1, envio.fotos.size)
        assertEquals(PasoReporte.ENVIADO, vm.estado.value.paso)
    }

    @Test
    fun enEsOtroProblemaSeEnviaComoIncidenteNuevo() = runTest {
        val vm = crearVm()
        vm.agregarFoto("content://foto/1")
        vm.siguiente()
        vm.moverPunto(-12.05121, -77.08531)
        vm.siguiente()
        vm.cambiarCategoria(CategoriasPiloto.VIAL.id)
        vm.cambiarDescripcion(descripcionValida)
        vm.siguiente()

        vm.enviarComoNuevo()

        assertEquals(TipoEnvio.NUEVO, mundo.cola.todos().single().tipo)
    }

    @Test
    fun retrocederConservaLoEscrito() = runTest {
        val vm = crearVm()
        vm.hastaCategoria()
        vm.cambiarCategoria(CategoriasPiloto.VIAL.id)
        vm.cambiarDescripcion(descripcionValida)

        assertTrue(vm.atras())
        assertEquals(PasoReporte.UBICACION, vm.estado.value.paso)
        assertNotNull(vm.estado.value.latitud)
        assertTrue(vm.atras())
        assertEquals(PasoReporte.FOTO, vm.estado.value.paso)
        assertEquals(1, vm.estado.value.fotos.size)
        assertFalse(vm.atras()) // en el primer paso la pantalla se cierra

        vm.siguiente()
        vm.siguiente()
        assertEquals(descripcionValida, vm.estado.value.descripcion)
        assertEquals(CategoriasPiloto.VIAL.id, vm.estado.value.categoriaId)
    }

    @Test
    fun reportarDesdeElWidgetConElReporteAbiertoVuelveALaFotoSinPerderElBorrador() = runTest {
        val vm = crearVm()
        vm.hastaCategoria()
        vm.cambiarCategoria(CategoriasPiloto.VIAL.id)
        vm.cambiarDescripcion(descripcionValida)

        vm.volverAlPasoFoto()

        val e = vm.estado.value
        assertEquals(PasoReporte.FOTO, e.paso)
        assertEquals(1, e.fotos.size)
        assertNotNull(e.latitud)
        assertEquals(CategoriasPiloto.VIAL.id, e.categoriaId)
        assertEquals(descripcionValida, e.descripcion)
    }

    @Test
    fun reportarDesdeElWidgetMientrasSeBuscanDuplicadosNoEnviaElReporteSolo() = runTest {
        val pausa = CompletableDeferred<Unit>()
        val lento = object : IncidenteRepository by mundo.incidentes {
            override suspend fun buscarDuplicados(latitud: Double, longitud: Double, categoriaId: Int): List<PosibleDuplicado> {
                pausa.await()
                return emptyList()
            }
        }
        val vm = crearVm(incidentes = lento)
        vm.hastaCategoria()
        vm.cambiarCategoria(CategoriasPiloto.RESIDUOS.id)
        vm.cambiarDescripcion(descripcionValida)
        vm.siguiente()

        vm.volverAlPasoFoto()
        pausa.complete(Unit)

        assertEquals(PasoReporte.FOTO, vm.estado.value.paso)
        assertFalse(vm.estado.value.buscandoDuplicados)
        assertTrue(mundo.cola.todos().isEmpty())
    }

    @Test
    fun reportarDesdeElWidgetTrasEnviarEmpiezaUnReporteNuevo() = runTest {
        val vm = crearVm()
        vm.hastaCategoria()
        vm.cambiarCategoria(CategoriasPiloto.RESIDUOS.id)
        vm.cambiarDescripcion(descripcionValida)
        vm.siguiente()
        assertEquals(PasoReporte.ENVIADO, vm.estado.value.paso)

        vm.volverAlPasoFoto()

        val e = vm.estado.value
        assertEquals(PasoReporte.FOTO, e.paso)
        assertEquals("cliente-2", e.clienteId)
        assertTrue(e.fotos.isEmpty())
        assertEquals("", e.descripcion)
        assertNull(e.envio)
        assertEquals(1, mundo.cola.todos().size) // el enviado sigue en la cola
    }

    @Test
    fun reportarDesdeElWidgetMientrasSeEncolaEmpiezaUnReporteNuevoAlTerminar() = runTest {
        val pausa = CompletableDeferred<Unit>()
        val lenta = object : ColaReportesRepository by mundo.cola {
            override suspend fun encolar(reporte: ReportePendiente) {
                pausa.await()
                mundo.cola.encolar(reporte)
            }
        }
        val vm = ReporteViewModel(
            estadoGuardado = SavedStateHandle(),
            incidentes = mundo.incidentes,
            cola = lenta,
            auth = mundo.auth,
            fotos = mundo.fotos,
            ubicacion = ubicacion,
            clasificador = mundo.clasificador,
            flags = FlagsApp(),
            nuevoId = { "cliente-${++contador}" },
        )
        vm.hastaCategoria()
        vm.cambiarCategoria(CategoriasPiloto.RESIDUOS.id)
        vm.cambiarDescripcion(descripcionValida)
        vm.siguiente()
        assertTrue(vm.estado.value.enviando)

        vm.volverAlPasoFoto()
        pausa.complete(Unit)

        assertEquals(PasoReporte.FOTO, vm.estado.value.paso)
        assertEquals("cliente-2", vm.estado.value.clienteId)
        assertEquals("cliente-1", mundo.cola.todos().single().clienteId)
    }

    @Test
    fun elBorradorSobreviveARotacionOMuerteDelProceso() = runTest {
        val primero = crearVm()
        primero.hastaCategoria()
        primero.cambiarCategoria(CategoriasPiloto.VIAL.id)
        primero.cambiarDescripcion(descripcionValida)
        assertTrue(primero.hayBorrador())

        // Un ViewModel nuevo con el mismo SavedStateHandle (lo que pasa tras rotar o recrear el proceso).
        val segundo = crearVm(manejador)

        val e = segundo.estado.value
        assertEquals(PasoReporte.CATEGORIA, e.paso)
        assertEquals(primero.estado.value.clienteId, e.clienteId)
        assertEquals(primero.estado.value.fotos, e.fotos)
        assertEquals(descripcionValida, e.descripcion)
        assertEquals(CategoriasPiloto.VIAL.id, e.categoriaId)
        assertEquals(primero.estado.value.latitud, e.latitud)
    }

    @Test
    fun alRestaurarSeDescartanLasFotosQueYaNoExisten() = runTest {
        val primero = crearVm()
        primero.agregarFoto("content://foto/1")
        mundo.fotos.guardadas.clear()

        val segundo = crearVm(manejador)

        assertTrue(segundo.estado.value.fotos.isEmpty())
    }

    @Test
    fun descartarElBorradorBorraLasFotosGuardadas() = runTest {
        val vm = crearVm()
        vm.agregarFoto("content://foto/1")

        vm.descartarBorrador()

        assertTrue(mundo.fotos.guardadas.isEmpty())
    }

    @Test
    fun sinSesionNoSeEncolaYSePideIniciarSesion() = runTest {
        val sinSesion = Mundo(sesion = false)
        val vm = crearVm(SavedStateHandle(), sinSesion)
        vm.hastaCategoria()
        vm.cambiarCategoria(CategoriasPiloto.RESIDUOS.id)
        vm.cambiarDescripcion(descripcionValida)

        vm.enviarComoNuevo()

        assertIs<ErrorCivika.SesionRequerida>(vm.estado.value.error)
        assertTrue(sinSesion.cola.todos().isEmpty())
    }

    @Test
    fun elEstadoDelEnvioSeActualizaCuandoLaColaLoEnvia() = runTest {
        val vm = crearVm()
        vm.hastaCategoria()
        vm.cambiarCategoria(CategoriasPiloto.RESIDUOS.id)
        vm.cambiarDescripcion(descripcionValida)
        vm.siguiente()

        mundo.cola.actualizar("cliente-1") { it.copy(estado = EstadoEnvio.ENVIADO, codigo = "CVK-000132") }

        assertEquals("CVK-000132", vm.estado.value.envio?.codigo)
        assertEquals(EstadoEnvio.ENVIADO, vm.estado.value.envio?.estado)
    }

    @Test
    fun siSeVuelveAtrasMientrasSeBuscanDuplicadosNoSeEnviaSolo() = runTest {
        val pausa = CompletableDeferred<Unit>()
        val lento = object : IncidenteRepository by mundo.incidentes {
            override suspend fun buscarDuplicados(latitud: Double, longitud: Double, categoriaId: Int): List<PosibleDuplicado> {
                pausa.await()
                return emptyList()
            }
        }
        val vm = ReporteViewModel(
            estadoGuardado = SavedStateHandle(),
            incidentes = lento,
            cola = mundo.cola,
            auth = mundo.auth,
            fotos = mundo.fotos,
            ubicacion = ubicacion,
            clasificador = mundo.clasificador,
            flags = FlagsApp(sugerenciaCategoria = true),
            nuevoId = { "cliente-lento" },
        )
        vm.hastaCategoria()
        vm.cambiarCategoria(CategoriasPiloto.RESIDUOS.id)
        vm.cambiarDescripcion(descripcionValida)
        vm.siguiente()
        assertEquals(PasoReporte.DUPLICADOS, vm.estado.value.paso)

        assertTrue(vm.atras()) // el usuario quiere corregir la descripción
        pausa.complete(Unit) // la búsqueda termina cuando ya volvió

        assertEquals(PasoReporte.CATEGORIA, vm.estado.value.paso)
        assertFalse(vm.estado.value.buscandoDuplicados)
        assertTrue(mundo.cola.todos().isEmpty())
    }

    // ---- Sugerencia de categoría (ADR-13) ----

    @Test
    fun conLaPrimeraFotoApareceLaSugerenciaSinSeleccionarseSola() = runTest {
        mundo.clasificador.etiquetas = listOf(EtiquetaImagen("Sky", 0.95f), EtiquetaImagen("Junk", 0.82f))
        val vm = crearVm()

        vm.hastaCategoria()

        val e = vm.estado.value
        assertEquals(CategoriasPiloto.RESIDUOS, e.categoriaSugerida)
        assertEquals(SugerenciaCategoria("residuos", 0.82f), e.sugerencia)
        assertNull(e.categoriaId)
        assertFalse(e.puedeContinuar)
    }

    @Test
    fun conElFlagApagadoNoSeClasificaLaFotoNiApareceElChip() = runTest {
        mundo.clasificador.etiquetas = listOf(EtiquetaImagen("Junk", 0.9f))
        val vm = crearVm(sugerenciaActiva = false)

        vm.hastaCategoria()

        assertTrue(mundo.clasificador.clasificadas.isEmpty())
        assertNull(vm.estado.value.categoriaSugerida)
    }

    @Test
    fun conElFlagApagadoUnaSugerenciaGuardadaNoVuelveNiSeEncola() = runTest {
        mundo.clasificador.etiquetas = listOf(EtiquetaImagen("Junk", 0.9f))
        crearVm().hastaCategoria() // un borrador de cuando la sugerencia estaba encendida

        val vm = crearVm(manejador, sugerenciaActiva = false)
        vm.cambiarCategoria(CategoriasPiloto.RESIDUOS.id)
        vm.cambiarDescripcion(descripcionValida)
        vm.siguiente()

        assertNull(vm.estado.value.categoriaSugerida)
        val envio = mundo.cola.todos().single()
        assertNull(envio.sugerencia)
    }

    @Test
    fun tocarLaSugerenciaSeleccionaSuCategoria() = runTest {
        mundo.clasificador.etiquetas = listOf(EtiquetaImagen("Stairs", 0.9f))
        val vm = crearVm()
        vm.hastaCategoria()

        vm.aceptarSugerencia()

        assertEquals(CategoriasPiloto.ACCESIBILIDAD.id, vm.estado.value.categoriaId)
    }

    @Test
    fun elCiudadanoPuedeIgnorarLaSugerenciaYElegirOtra() = runTest {
        mundo.clasificador.etiquetas = listOf(EtiquetaImagen("Road", 0.75f))
        val vm = crearVm()
        vm.hastaCategoria()

        vm.cambiarCategoria(CategoriasPiloto.RESIDUOS.id)

        val e = vm.estado.value
        assertEquals(CategoriasPiloto.RESIDUOS.id, e.categoriaId)
        // La sugerencia sigue en el estado aunque no se haya elegido: al enviarla se mide el acierto (ADR-13).
        assertEquals(CategoriasPiloto.VIAL, e.categoriaSugerida)
    }

    @Test
    fun alEnviarLaColaGuardaLaSugerenciaAunqueSeHayaElegidoOtra() = runTest {
        mundo.clasificador.etiquetas = listOf(EtiquetaImagen("Road", 0.75f))
        val vm = crearVm()
        vm.hastaCategoria()
        vm.cambiarCategoria(CategoriasPiloto.RESIDUOS.id) // sin incidentes parecidos: sale solo
        vm.cambiarDescripcion(descripcionValida)

        vm.siguiente()

        val envio = mundo.cola.todos().single()
        assertEquals(CategoriasPiloto.RESIDUOS.id, envio.categoriaId)
        assertEquals(SugerenciaRegistrada(CategoriasPiloto.VIAL.id, 0.75f), envio.sugerencia)
    }

    @Test
    fun sinSugerenciaLaColaNoInventaUna() = runTest {
        mundo.clasificador.etiquetas = listOf(EtiquetaImagen("Cat", 0.99f))
        val vm = crearVm()
        vm.hastaCategoria()
        vm.cambiarCategoria(CategoriasPiloto.RESIDUOS.id)
        vm.cambiarDescripcion(descripcionValida)

        vm.siguiente()

        val envio = mundo.cola.todos().single()
        assertNull(envio.sugerencia)
    }

    @Test
    fun siLaCategoriaSugeridaNoEstaDisponibleNoSeEncolaLaConfianzaSola() = runTest {
        mundo.clasificador.etiquetas = listOf(EtiquetaImagen("Stairs", 0.9f)) // accesibilidad, que no está activa
        val sinAccesibilidad = object : IncidenteRepository by mundo.incidentes {
            override suspend fun categorias() = listOf(CategoriasPiloto.VIAL, CategoriasPiloto.RESIDUOS)
        }
        val vm = crearVm(incidentes = sinAccesibilidad)
        vm.hastaCategoria()
        vm.cambiarCategoria(CategoriasPiloto.RESIDUOS.id)
        vm.cambiarDescripcion(descripcionValida)

        vm.siguiente()

        val envio = mundo.cola.todos().single()
        assertNull(envio.sugerencia)
    }

    @Test
    fun apoyarUnIncidenteNoEncolaLaSugerencia() = runTest {
        // apoyar_incidente no registra sugerencias: solo crear_reporte las mide (ADR-13).
        mundo.clasificador.etiquetas = listOf(EtiquetaImagen("Road", 0.8f))
        val vm = crearVm()
        vm.agregarFoto("content://foto/1")
        vm.siguiente()
        vm.moverPunto(-12.05121, -77.08531) // a metros del bache CVK-000124
        vm.siguiente()
        vm.cambiarCategoria(CategoriasPiloto.VIAL.id)
        vm.cambiarDescripcion(descripcionValida)
        vm.siguiente()

        vm.apoyar(vm.estado.value.duplicados.single())

        val envio = mundo.cola.todos().single()
        assertEquals(TipoEnvio.APOYO, envio.tipo)
        assertNull(envio.sugerencia)
    }

    @Test
    fun conPocaConfianzaONadaQueEncajeNoHaySugerencia() = runTest {
        mundo.clasificador.etiquetas = listOf(EtiquetaImagen("Junk", 0.55f), EtiquetaImagen("Cat", 0.99f))
        val vm = crearVm()

        vm.hastaCategoria()

        assertNull(vm.estado.value.sugerencia)
        assertNull(vm.estado.value.categoriaSugerida)
    }

    @Test
    fun unaCategoriaQueNoEstaDisponibleNoSeSugiere() = runTest {
        mundo.clasificador.etiquetas = listOf(EtiquetaImagen("Junk", 0.9f))
        val sinResiduos = object : IncidenteRepository by mundo.incidentes {
            override suspend fun categorias() = listOf(CategoriasPiloto.VIAL, CategoriasPiloto.ACCESIBILIDAD)
        }
        val vm = crearVm(incidentes = sinResiduos)
        vm.hastaCategoria()

        vm.aceptarSugerencia()

        assertNull(vm.estado.value.categoriaSugerida)
        assertNull(vm.estado.value.categoriaId)
    }

    @Test
    fun soloSeClasificaLaPrimeraFotoYNuncaSaleDelCelular() = runTest {
        mundo.clasificador.etiquetas = listOf(EtiquetaImagen("Junk", 0.8f))
        val vm = crearVm()

        vm.agregarFoto("content://foto/1")
        vm.agregarFoto("content://foto/2")

        // Se clasifica la copia ya guardada en el celular, no el origen, y solo una vez.
        assertEquals(listOf(vm.estado.value.fotos.first()), mundo.clasificador.clasificadas)
    }

    @Test
    fun siElClasificadorFallaLaFotoSeAgregaIgualYNoHaySugerencia() = runTest {
        mundo.clasificador.fallar = true
        val vm = crearVm()

        vm.agregarFoto("content://foto/1")

        assertEquals(1, vm.estado.value.fotos.size)
        assertFalse(vm.estado.value.errorFoto)
        assertNull(vm.estado.value.sugerencia)
    }

    @Test
    fun alQuitarTodasLasFotosLaSugerenciaSeVaYLaNuevaPrimeraFotoSeClasifica() = runTest {
        mundo.clasificador.etiquetas = listOf(EtiquetaImagen("Junk", 0.8f))
        val vm = crearVm()
        vm.agregarFoto("content://foto/1")

        vm.quitarFoto(vm.estado.value.fotos.single())
        assertNull(vm.estado.value.sugerencia)

        mundo.clasificador.etiquetas = listOf(EtiquetaImagen("Road", 0.7f))
        vm.agregarFoto("content://foto/2")
        assertEquals("vial", vm.estado.value.sugerencia?.serviceCode)
    }

    @Test
    fun siSeQuitaLaPrimeraFotoSeClasificaLaQueQuedaPrimera() = runTest {
        mundo.clasificador.etiquetas = listOf(EtiquetaImagen("Junk", 0.8f))
        val vm = crearVm()
        vm.agregarFoto("content://foto/1")
        mundo.clasificador.etiquetas = listOf(EtiquetaImagen("Road", 0.7f))
        vm.agregarFoto("content://foto/2")

        vm.quitarFoto(vm.estado.value.fotos.first())

        assertEquals("vial", vm.estado.value.sugerencia?.serviceCode)
        assertEquals(vm.estado.value.fotos.single(), mundo.clasificador.clasificadas.last())
    }

    @Test
    fun siElProcesoMuereAntesDeClasificarSeClasificaAlVolver() = runTest {
        val sinRespuesta = object : ClasificadorImagen {
            override suspend fun etiquetar(ruta: String): List<EtiquetaImagen> = awaitCancellation()
        }
        val primero = ReporteViewModel(
            estadoGuardado = manejador,
            incidentes = mundo.incidentes,
            cola = mundo.cola,
            auth = mundo.auth,
            fotos = mundo.fotos,
            ubicacion = ubicacion,
            clasificador = sinRespuesta,
            flags = FlagsApp(sugerenciaCategoria = true),
            nuevoId = { "cliente-muerto" },
        )
        primero.agregarFoto("content://foto/1")
        mundo.clasificador.etiquetas = listOf(EtiquetaImagen("Stairs", 0.9f))

        val segundo = crearVm(manejador)

        assertEquals("accesibilidad", segundo.estado.value.sugerencia?.serviceCode)
    }

    @Test
    fun laSugerenciaSobreviveALaMuerteDelProceso() = runTest {
        mundo.clasificador.etiquetas = listOf(EtiquetaImagen("Junk", 0.8f))
        crearVm().hastaCategoria()

        val segundo = crearVm(manejador)

        assertEquals(SugerenciaCategoria("residuos", 0.8f), segundo.estado.value.sugerencia)
        assertEquals(1, mundo.clasificador.clasificadas.size) // no se vuelve a clasificar
    }
}
