package pe.civika.app.feature.reporte

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import app.cash.turbine.test
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import pe.civika.app.FakeUbicacion
import pe.civika.app.FlagsApp
import pe.civika.app.Mundo
import pe.civika.app.PruebaViewModel
import pe.civika.app.device.ClasificadorImagen
import pe.civika.app.device.UbicacionObtenida
import pe.civika.shared.data.ColaReportesRepository
import pe.civika.shared.data.ENTIDAD_PILOTO
import pe.civika.shared.data.RuteoDemo
import pe.civika.shared.data.IncidenteRepository
import pe.civika.shared.domain.Categoria
import pe.civika.shared.domain.CategoriasPiloto
import pe.civika.shared.domain.EntidadResumen
import pe.civika.shared.domain.ErrorCivika
import pe.civika.shared.domain.EstadoEnvio
import pe.civika.shared.domain.EtiquetaImagen
import pe.civika.shared.domain.MotivoError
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
        conectividad = mundo.conectividad,
        nuevoId = { "cliente-${++contador}" },
    )

    private val descripcionValida = "Bache profundo frente a la puerta 3"

    /** Paso 1 con foto y [categoriaId] elegida, hasta el paso del lugar. */
    private fun ReporteViewModel.hastaLugar(categoriaId: Int = CategoriasPiloto.RESIDUOS.id) {
        agregarFoto("content://foto/1")
        cambiarCategoria(categoriaId)
        siguiente()
    }

    /** Hasta el paso de revisar, en el centro del campus (sin reportes parecidos de residuos). */
    private fun ReporteViewModel.hastaRevisar(categoriaId: Int = CategoriasPiloto.RESIDUOS.id) {
        hastaLugar(categoriaId)
        ubicarme()
        cambiarDescripcion(descripcionValida)
        siguiente()
    }

    /** Hasta el paso de revisar a metros del bache CVK-000124, que es «pistas y veredas». */
    private fun ReporteViewModel.hastaRevisarJuntoAlBache() {
        hastaLugar(CategoriasPiloto.VIAL.id)
        moverPunto(-12.05121, -77.08531)
        cambiarDescripcion(descripcionValida)
        siguiente()
    }

    /** La cola de prueba no envía: aquí se hace lo que haría el worker al recibir la respuesta del servidor. */
    private fun marcarEnviado(clienteId: String = "cliente-1", entidad: String? = "Universidad Nacional Mayor de San Marcos") =
        mundo.cola.actualizar(clienteId) {
            it.copy(estado = EstadoEnvio.ENVIADO, incidenteCreadoId = "demo-132", codigo = "CVK-000132", entidad = entidad)
        }

    @Test
    fun empiezaEnElPrimerPasoDeTresSinPoderContinuar() = runTest {
        val vm = crearVm()

        assertEquals(PasoReporte.FOTO, vm.estado.value.paso)
        assertFalse(vm.estado.value.puedeContinuar)
        assertEquals(1f / 3, vm.estado.value.progreso)
        assertEquals(3, PasoReporte.entries.size)
    }

    @Test
    fun elPaso1PideFotoYCategoria() = runTest {
        val vm = crearVm()

        vm.agregarFoto("content://foto/1")
        assertFalse(vm.estado.value.puedeContinuar)
        vm.siguiente()
        assertEquals(PasoReporte.FOTO, vm.estado.value.paso)

        vm.cambiarCategoria(CategoriasPiloto.ALUMBRADO.id)
        assertTrue(vm.estado.value.puedeContinuar)
        vm.siguiente()
        assertEquals(PasoReporte.LUGAR, vm.estado.value.paso)
        assertEquals(2f / 3, vm.estado.value.progreso)
    }

    @Test
    fun sinFotoNoSePasaDelPaso1AunqueHayaCategoria() = runTest {
        val vm = crearVm()
        vm.cambiarCategoria(CategoriasPiloto.RESIDUOS.id)

        vm.siguiente()

        assertEquals(PasoReporte.FOTO, vm.estado.value.paso)
    }

    @Test
    fun haySieteCategoriasParaElegir() = runTest {
        val vm = crearVm()

        assertEquals(7, vm.estado.value.categorias.size)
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
    fun elLugarDebeEstarDentroDeLaZonaPiloto() = runTest {
        val vm = crearVm()
        vm.hastaLugar()
        vm.cambiarDescripcion(descripcionValida)

        vm.moverPunto(-12.0464, -77.0428) // Plaza de Armas: fuera del piloto
        assertTrue(vm.estado.value.fueraDeZona)
        assertFalse(vm.estado.value.puedeContinuar)
        vm.siguiente()
        assertEquals(PasoReporte.LUGAR, vm.estado.value.paso)

        vm.moverPunto(ZonaPiloto.centro.latitud, ZonaPiloto.centro.longitud)
        vm.siguiente()
        assertEquals(PasoReporte.REVISAR, vm.estado.value.paso)
    }

    @Test
    fun laDescripcionCortaNoDejaPasarARevisarYMuestraElError() = runTest {
        val vm = crearVm()
        vm.hastaLugar()
        vm.ubicarme()

        vm.cambiarDescripcion("bache")
        vm.siguiente()

        assertEquals(PasoReporte.LUGAR, vm.estado.value.paso)
        assertTrue(vm.estado.value.intentoLugar)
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

    // ---- Paso 3: revisar y enviar ----

    @Test
    fun alRevisarDiceQuienLoAtenderaYNoEnviaSolo() = runTest {
        val vm = crearVm()

        vm.hastaRevisar()

        val e = vm.estado.value
        assertEquals(PasoReporte.REVISAR, e.paso)
        assertEquals(Atencion.Entidad(RuteoDemo.UNMSM), e.atencion)
        assertTrue(e.duplicados.isEmpty())
        assertTrue(e.puedeContinuar)
        assertTrue(mundo.cola.todos().isEmpty()) // sin reportes parecidos ya no sale solo: espera a «Enviar reporte»
    }

    @Test
    fun fueraDelCampusLoAtiendeLaEntidadDeEsaCategoria() = runTest {
        val vm = crearVm()
        vm.hastaLugar(CategoriasPiloto.AGUA.id)
        vm.moverPunto(-12.0498, -77.0791) // alrededores
        vm.cambiarDescripcion(descripcionValida)

        vm.siguiente()

        assertEquals(Atencion.Entidad(RuteoDemo.SEDAPAL), vm.estado.value.atencion)
    }

    @Test
    fun sinReglaDeRuteoLoRevisaModeracion() = runTest {
        val sinRegla = object : IncidenteRepository by mundo.incidentes {
            override suspend fun entidadQueAtiende(latitud: Double, longitud: Double, serviceCode: String): EntidadResumen? = null
        }
        val vm = crearVm(incidentes = sinRegla)

        vm.hastaRevisar()

        assertEquals(Atencion.Moderacion, vm.estado.value.atencion)
    }

    @Test
    fun conUbicacionSimuladaLoRevisaModeracionSinPreguntar() = runTest {
        ubicacion.resultado = UbicacionObtenida(ZonaPiloto.centro.latitud, ZonaPiloto.centro.longitud, simulada = true)
        val vm = crearVm()

        vm.hastaRevisar()

        assertEquals(Atencion.Moderacion, vm.estado.value.atencion)
    }

    @Test
    fun siNoSePuedeSaberQuienLoAtiendeNoSeMuestraNadaYSeEnviaIgual() = runTest {
        val falla = object : IncidenteRepository by mundo.incidentes {
            override suspend fun entidadQueAtiende(latitud: Double, longitud: Double, serviceCode: String): EntidadResumen? =
                throw ErrorCivika.SinConexion()
        }
        val vm = crearVm(incidentes = falla)
        vm.hastaRevisar()
        assertEquals(Atencion.Desconocida, vm.estado.value.atencion)

        vm.enviar()

        assertEquals(1, mundo.cola.todos().size)
    }

    @Test
    fun enviarEncolaElReporteYAlLlegarVaAlDetalleConCodigoYEntidad() = runTest {
        val vm = crearVm()
        vm.hastaRevisar()

        vm.estado.test {
            vm.enviar()
            val envio = mundo.cola.todos().single()
            assertEquals(TipoEnvio.NUEVO, envio.tipo)
            assertEquals("cliente-1", envio.clienteId)
            assertEquals(mundo.usuario.id, envio.usuarioId)
            assertEquals(1, envio.fotos.size)
            assertEquals(descripcionValida, envio.descripcion)
            assertTrue(expectMostRecentItem().enviando)

            marcarEnviado()

            val salida = assertIs<SalidaReporte.Detalle>(awaitItem().salida)
            assertEquals(SalidaReporte.Detalle("demo-132", "CVK-000132", "Universidad Nacional Mayor de San Marcos", apoyo = false), salida)
            cancelAndIgnoreRemainingEvents()
        }
        assertFalse(vm.estado.value.enviando)
        assertFalse(vm.hayBorrador())
    }

    @Test
    fun sinSenalElReporteQuedaGuardadoYVaAMisReportes() = runTest {
        mundo.conectividad.conectada.value = false
        val vm = crearVm()
        vm.hastaRevisar()

        vm.enviar()

        assertEquals(1, mundo.cola.todos().size)
        assertEquals(SalidaReporte.MisReportes(conError = false), vm.estado.value.salida)
    }

    @Test
    fun siElPrimerIntentoFallaPorLaRedVaAMisReportes() = runTest {
        val vm = crearVm()
        vm.hastaRevisar()
        vm.enviar()

        mundo.cola.actualizar("cliente-1") { it.copy(motivoError = MotivoError.SIN_CONEXION, intentos = 1) }

        assertEquals(SalidaReporte.MisReportes(conError = false), vm.estado.value.salida)
    }

    @Test
    fun siElServidorLoRechazaVaAMisReportesConElError() = runTest {
        val vm = crearVm()
        vm.hastaRevisar()
        vm.enviar()

        mundo.cola.actualizar("cliente-1") { it.copy(estado = EstadoEnvio.ERROR, motivoError = MotivoError.DATOS) }

        assertEquals(SalidaReporte.MisReportes(conError = true), vm.estado.value.salida)
    }

    @Test
    fun siLaColaTardaDemasiadoVaAMisReportesConElReporteGuardado() = runTest {
        val vm = crearVm()
        vm.hastaRevisar()
        vm.enviar()
        assertNull(vm.estado.value.salida)

        advanceTimeBy(ReporteViewModel.ESPERA_ENVIO_MS + 1)

        assertEquals(SalidaReporte.MisReportes(conError = false), vm.estado.value.salida)
        assertEquals(1, mundo.cola.todos().size)
    }

    @Test
    fun laSalidaSeAtiendeUnaSolaVez() = runTest {
        val vm = crearVm()
        vm.hastaRevisar()
        vm.enviar()
        marcarEnviado()

        vm.salidaAtendida()

        assertNull(vm.estado.value.salida)
    }

    @Test
    fun noSeEnviaDosVeces() = runTest {
        val vm = crearVm()
        vm.hastaRevisar()

        vm.enviar()
        vm.enviar()
        vm.siguiente()

        assertEquals(1, mundo.cola.todos().size)
    }

    @Test
    fun conUnIncidenteCercanoLoOfreceAlRevisarYApoyarLoEncolaConLasFotos() = runTest {
        val vm = crearVm()
        vm.hastaRevisarJuntoAlBache()

        assertEquals(PasoReporte.REVISAR, vm.estado.value.paso)
        val parecido = vm.estado.value.duplicados.single()
        assertEquals("CVK-000124", parecido.codigo)
        assertTrue(mundo.cola.todos().isEmpty())

        vm.apoyar(parecido)

        val envio = mundo.cola.todos().single()
        assertEquals(TipoEnvio.APOYO, envio.tipo)
        assertEquals("demo-124", envio.incidenteId)
        assertEquals(1, envio.fotos.size)

        mundo.cola.actualizar("cliente-1") {
            it.copy(estado = EstadoEnvio.ENVIADO, incidenteCreadoId = "demo-124", codigo = "CVK-000124", entidad = ENTIDAD_PILOTO)
        }
        assertEquals(SalidaReporte.Detalle("demo-124", "CVK-000124", ENTIDAD_PILOTO, apoyo = true), vm.estado.value.salida)
    }

    @Test
    fun conUnIncidenteCercanoIgualSePuedeEnviarComoNuevo() = runTest {
        val vm = crearVm()
        vm.hastaRevisarJuntoAlBache()

        vm.enviar()

        assertEquals(TipoEnvio.NUEVO, mundo.cola.todos().single().tipo)
    }

    @Test
    fun retrocederConservaLoEscrito() = runTest {
        val vm = crearVm()
        vm.hastaRevisar(CategoriasPiloto.VIAL.id)

        assertTrue(vm.atras())
        assertEquals(PasoReporte.LUGAR, vm.estado.value.paso)
        assertNotNull(vm.estado.value.latitud)
        assertEquals(descripcionValida, vm.estado.value.descripcion)
        assertTrue(vm.atras())
        assertEquals(PasoReporte.FOTO, vm.estado.value.paso)
        assertEquals(1, vm.estado.value.fotos.size)
        assertEquals(CategoriasPiloto.VIAL.id, vm.estado.value.categoriaId)
        assertFalse(vm.atras()) // en el primer paso la pantalla se cierra

        vm.siguiente()
        vm.siguiente()
        assertEquals(PasoReporte.REVISAR, vm.estado.value.paso)
    }

    @Test
    fun siSeVuelveAtrasMientrasSeBuscanDuplicadosLaBusquedaSeOlvida() = runTest {
        val pausa = CompletableDeferred<Unit>()
        val lento = object : IncidenteRepository by mundo.incidentes {
            override suspend fun buscarDuplicados(latitud: Double, longitud: Double, categoriaId: Int): List<PosibleDuplicado> {
                pausa.await()
                return mundo.incidentes.buscarDuplicados(latitud, longitud, categoriaId)
            }
        }
        val vm = crearVm(incidentes = lento)
        vm.hastaRevisarJuntoAlBache()
        assertTrue(vm.estado.value.buscandoDuplicados)

        assertTrue(vm.atras())
        pausa.complete(Unit)

        assertEquals(PasoReporte.LUGAR, vm.estado.value.paso)
        assertFalse(vm.estado.value.buscandoDuplicados)
        assertTrue(vm.estado.value.duplicados.isEmpty())
    }

    @Test
    fun conElReporteYaEnLaColaAtrasCierraLaPantallaSinBorrarLasFotos() = runTest {
        val vm = crearVm()
        vm.hastaRevisar()
        vm.enviar()

        assertFalse(vm.atras())
        vm.descartarBorrador()

        assertEquals(1, mundo.fotos.guardadas.size)
    }

    @Test
    fun reportarDesdeElWidgetConElReporteAbiertoVuelveALaFotoSinPerderElBorrador() = runTest {
        val vm = crearVm()
        vm.hastaRevisar(CategoriasPiloto.VIAL.id)

        vm.volverAlPasoFoto()

        val e = vm.estado.value
        assertEquals(PasoReporte.FOTO, e.paso)
        assertEquals(1, e.fotos.size)
        assertNotNull(e.latitud)
        assertEquals(CategoriasPiloto.VIAL.id, e.categoriaId)
        assertEquals(descripcionValida, e.descripcion)
    }

    @Test
    fun reportarDesdeElWidgetTrasEnviarEmpiezaUnReporteNuevo() = runTest {
        val vm = crearVm()
        vm.hastaRevisar()
        vm.enviar()
        assertTrue(vm.estado.value.encolado)

        vm.volverAlPasoFoto()

        val e = vm.estado.value
        assertEquals(PasoReporte.FOTO, e.paso)
        assertEquals("cliente-2", e.clienteId)
        assertTrue(e.fotos.isEmpty())
        assertEquals("", e.descripcion)
        assertFalse(e.encolado)
        assertFalse(e.enviando)
        assertEquals(1, mundo.cola.todos().size) // el enviado sigue en la cola

        marcarEnviado() // el primero llega después: ya no se navega por él
        assertNull(vm.estado.value.salida)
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
            conectividad = mundo.conectividad,
            nuevoId = { "cliente-${++contador}" },
        )
        vm.hastaRevisar()
        vm.enviar()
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
        primero.hastaRevisar(CategoriasPiloto.VIAL.id)
        assertTrue(primero.hayBorrador())

        // Un ViewModel nuevo con el mismo SavedStateHandle (lo que pasa tras rotar o recrear el proceso).
        val segundo = crearVm(manejador)

        val e = segundo.estado.value
        assertEquals(PasoReporte.REVISAR, e.paso)
        assertEquals(primero.estado.value.clienteId, e.clienteId)
        assertEquals(primero.estado.value.fotos, e.fotos)
        assertEquals(descripcionValida, e.descripcion)
        assertEquals(CategoriasPiloto.VIAL.id, e.categoriaId)
        assertEquals(primero.estado.value.latitud, e.latitud)
        // Lo que depende de la red se vuelve a pedir.
        assertEquals(Atencion.Entidad(RuteoDemo.UNMSM), e.atencion)
    }

    @Test
    fun siElProcesoMuereEsperandoElEnvioAlVolverSigueEsperandoYNavega() = runTest {
        crearVm().apply {
            hastaRevisar()
            enviar()
        }

        val segundo = crearVm(manejador)
        assertTrue(segundo.estado.value.enviando)
        marcarEnviado()

        assertIs<SalidaReporte.Detalle>(segundo.estado.value.salida)
    }

    @Test
    fun unBorradorDeLaVersionDeCincoPasosSeRestauraSinFallar() = runTest {
        val foto = "/reportes/viejo/0.jpg"
        mundo.fotos.guardadas += foto
        fun viejo(paso: String) = SavedStateHandle(
            mapOf(
                "paso" to paso,
                "cliente_id" to "viejo",
                "fotos" to arrayListOf(foto),
                "latitud" to ZonaPiloto.centro.latitud,
                "longitud" to ZonaPiloto.centro.longitud,
                "categoria" to CategoriasPiloto.VIAL.id,
                "descripcion" to descripcionValida,
            ),
        )

        assertEquals(PasoReporte.LUGAR, crearVm(viejo("UBICACION")).estado.value.paso)
        assertEquals(PasoReporte.LUGAR, crearVm(viejo("CATEGORIA")).estado.value.paso)
        assertEquals(PasoReporte.REVISAR, crearVm(viejo("DUPLICADOS")).estado.value.paso)
        assertEquals(PasoReporte.FOTO, crearVm(viejo("OTRO")).estado.value.paso)
        val enviado = crearVm(viejo("ENVIADO")).estado.value
        assertEquals(PasoReporte.REVISAR, enviado.paso)
        assertTrue(enviado.encolado)
    }

    @Test
    fun restauradoEnRevisarSinPoderCargarLasCategoriasNoOfreceUnEnvioQueNoHaceNada() = runTest {
        crearVm().hastaRevisar()
        val sinCategorias = object : IncidenteRepository by mundo.incidentes {
            override suspend fun categorias(): List<Categoria> = throw ErrorCivika.SinConexion()
        }

        val vm = crearVm(manejador, incidentes = sinCategorias)

        assertEquals(PasoReporte.REVISAR, vm.estado.value.paso)
        assertFalse(vm.estado.value.puedeContinuar)
    }

    @Test
    fun unBorradorViejoSinCategoriaVuelveAlPaso1() = runTest {
        val foto = "/reportes/viejo/0.jpg"
        mundo.fotos.guardadas += foto
        val viejo = SavedStateHandle(mapOf("paso" to "CATEGORIA", "cliente_id" to "viejo", "fotos" to arrayListOf(foto)))

        assertEquals(PasoReporte.FOTO, crearVm(viejo).estado.value.paso)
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
        vm.hastaRevisar()

        vm.enviar()

        assertIs<ErrorCivika.SesionRequerida>(vm.estado.value.error)
        assertTrue(sinSesion.cola.todos().isEmpty())
    }

    // ---- Sugerencia de categoría (ADR-13) ----

    @Test
    fun conLaPrimeraFotoApareceLaSugerenciaSinSeleccionarseSola() = runTest {
        mundo.clasificador.etiquetas = listOf(EtiquetaImagen("Sky", 0.95f), EtiquetaImagen("Junk", 0.82f))
        val vm = crearVm()

        vm.agregarFoto("content://foto/1")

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

        vm.agregarFoto("content://foto/1")

        assertTrue(mundo.clasificador.clasificadas.isEmpty())
        assertNull(vm.estado.value.categoriaSugerida)
    }

    @Test
    fun conElFlagApagadoUnaSugerenciaGuardadaNoVuelveNiSeEncola() = runTest {
        mundo.clasificador.etiquetas = listOf(EtiquetaImagen("Junk", 0.9f))
        crearVm().agregarFoto("content://foto/1") // un borrador de cuando la sugerencia estaba encendida

        val vm = crearVm(manejador, sugerenciaActiva = false)
        vm.cambiarCategoria(CategoriasPiloto.RESIDUOS.id)
        vm.siguiente()
        vm.ubicarme()
        vm.cambiarDescripcion(descripcionValida)
        vm.siguiente()
        vm.enviar()

        assertNull(vm.estado.value.categoriaSugerida)
        val envio = mundo.cola.todos().single()
        assertNull(envio.sugerencia)
    }

    @Test
    fun tocarLaSugerenciaSeleccionaSuCategoria() = runTest {
        mundo.clasificador.etiquetas = listOf(EtiquetaImagen("Stairs", 0.9f))
        val vm = crearVm()
        vm.agregarFoto("content://foto/1")

        vm.aceptarSugerencia()

        assertEquals(CategoriasPiloto.ACCESIBILIDAD.id, vm.estado.value.categoriaId)
    }

    @Test
    fun elCiudadanoPuedeIgnorarLaSugerenciaYElegirOtra() = runTest {
        mundo.clasificador.etiquetas = listOf(EtiquetaImagen("Road", 0.75f))
        val vm = crearVm()
        vm.agregarFoto("content://foto/1")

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
        vm.hastaRevisar()

        vm.enviar()

        val envio = mundo.cola.todos().single()
        assertEquals(CategoriasPiloto.RESIDUOS.id, envio.categoriaId)
        assertEquals(SugerenciaRegistrada(CategoriasPiloto.VIAL.id, 0.75f), envio.sugerencia)
    }

    @Test
    fun sinSugerenciaLaColaNoInventaUna() = runTest {
        mundo.clasificador.etiquetas = listOf(EtiquetaImagen("Cat", 0.99f))
        val vm = crearVm()
        vm.hastaRevisar()

        vm.enviar()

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
        vm.hastaRevisar()

        vm.enviar()

        val envio = mundo.cola.todos().single()
        assertNull(envio.sugerencia)
    }

    @Test
    fun apoyarUnIncidenteNoEncolaLaSugerencia() = runTest {
        // apoyar_incidente no registra sugerencias: solo crear_reporte las mide (ADR-13).
        mundo.clasificador.etiquetas = listOf(EtiquetaImagen("Road", 0.8f))
        val vm = crearVm()
        vm.hastaRevisarJuntoAlBache()

        vm.apoyar(vm.estado.value.duplicados.single())

        val envio = mundo.cola.todos().single()
        assertEquals(TipoEnvio.APOYO, envio.tipo)
        assertNull(envio.sugerencia)
    }

    @Test
    fun conPocaConfianzaONadaQueEncajeNoHaySugerencia() = runTest {
        mundo.clasificador.etiquetas = listOf(EtiquetaImagen("Junk", 0.55f), EtiquetaImagen("Cat", 0.99f))
        val vm = crearVm()

        vm.agregarFoto("content://foto/1")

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
        vm.agregarFoto("content://foto/1")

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
            conectividad = mundo.conectividad,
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
        crearVm().agregarFoto("content://foto/1")

        val segundo = crearVm(manejador)

        assertEquals(SugerenciaCategoria("residuos", 0.8f), segundo.estado.value.sugerencia)
        assertEquals(1, mundo.clasificador.clasificadas.size) // no se vuelve a clasificar
    }
}
