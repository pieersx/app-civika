package pe.civika.shared.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import pe.civika.shared.di.ModoApp
import pe.civika.shared.di.Repositorios
import pe.civika.shared.di.crearSharedModule
import pe.civika.shared.di.sharedModule
import pe.civika.shared.domain.CategoriasPiloto
import pe.civika.shared.domain.CifrasZona
import pe.civika.shared.domain.EntidadResumen
import pe.civika.shared.domain.ErrorCivika
import pe.civika.shared.domain.Estado
import pe.civika.shared.domain.EstadoEnvio
import pe.civika.shared.domain.EstadoSesion
import pe.civika.shared.domain.Relacion
import pe.civika.shared.domain.ReporteNuevo
import pe.civika.shared.domain.ReportePendiente
import pe.civika.shared.domain.ResultadoRegistro
import pe.civika.shared.domain.TipoEnvio
import pe.civika.shared.domain.Usuario
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Los repositorios de ejemplo se comportan como el contrato SQL: son la base de las pruebas de los ViewModels. */
class FakesTest {

    private val demo = DatosDemo()
    private val auth = FakeAuthRepository(demo)
    private val incidentes = FakeIncidenteRepository(demo)

    @Test
    fun sinSesionSePuedeExplorarPeroNoApoyar() = runTest {
        assertTrue(incidentes.listar().isNotEmpty())
        assertNotNull(incidentes.detalle("demo-124"))
        assertFailsWith<ErrorCivika.SesionRequerida> { incidentes.apoyar("c", "demo-124") }
        assertFailsWith<ErrorCivika.SesionRequerida> { incidentes.misIncidentes() }
    }

    @Test
    fun laListaPublicaNoTraeRechazadosYElDetalleDeUnoAjenoNoExiste() = runTest {
        assertTrue(incidentes.listar().none { it.estado == Estado.RECHAZADO })
        assertNull(incidentes.detalle("demo-090"))
    }

    @Test
    fun registrarseIniciaSesionYCerrarSesionLaTermina() = runTest {
        assertEquals(ResultadoRegistro.SESION_INICIADA, auth.registrar("Ana", "ana@unmsm.edu.pe", "secreto123", "2026-10"))
        assertEquals("Ana", assertIs<EstadoSesion.Activa>(auth.sesion.value).usuario.nombre)

        auth.cerrarSesion()

        assertEquals(EstadoSesion.SinSesion, auth.sesion.value)
    }

    @Test
    fun elRegistroPuedePedirConfirmarElCorreo() = runTest {
        assertEquals(ResultadoRegistro.CONFIRMAR_CORREO, auth.registrar("Ana", "confirmar@unmsm.edu.pe", "secreto123", "2026-10"))
        assertEquals(EstadoSesion.SinSesion, auth.sesion.value)
    }

    @Test
    fun apoyarYRetirarElApoyoCambiaElContador() = runTest {
        auth.iniciarSesion("ana@unmsm.edu.pe", "secreto123")
        val antes = incidentes.detalle("demo-124")!!.incidente.apoyos

        incidentes.apoyar("c-1", "demo-124")
        incidentes.apoyar("c-2", "demo-124") // segundo toque: no duplica
        assertEquals(antes + 1, incidentes.detalle("demo-124")!!.incidente.apoyos)
        assertTrue(incidentes.detalle("demo-124")!!.yoApoyo)

        incidentes.retirarApoyo("demo-124")
        assertEquals(antes, incidentes.detalle("demo-124")!!.incidente.apoyos)
        assertFalse(incidentes.detalle("demo-124")!!.yoApoyo)
    }

    @Test
    fun noSeApoyaLoPropioNiLoCerrado() = runTest {
        auth.iniciarSesion("ana@unmsm.edu.pe", "secreto123")
        val reporte = FakeReporteRepository(demo).crear(
            pe.civika.shared.domain.ReporteNuevo("c-9", -12.0575, -77.0845, CategoriasPiloto.VIAL.id, "Bache profundo en la pista", listOf("u/f.jpg")),
        )

        assertFailsWith<ErrorCivika.DatosInvalidos> { incidentes.apoyar("c-3", reporte.incidenteId) }
        assertFailsWith<ErrorCivika.DatosInvalidos> { incidentes.apoyar("c-4", "demo-087") } // propio y resuelto
        assertEquals(Relacion.AUTOR, incidentes.misIncidentes().first { it.incidente.id == reporte.incidenteId }.relacion)
    }

    @Test
    fun buscarDuplicadosSoloDevuelveLosDeLaMismaCategoriaDentroDelRadio() = runTest {
        auth.iniciarSesion("ana@unmsm.edu.pe", "secreto123")

        val cerca = incidentes.buscarDuplicados(-12.05121, -77.08531, CategoriasPiloto.VIAL.id)
        val otraCategoria = incidentes.buscarDuplicados(-12.05121, -77.08531, CategoriasPiloto.RESIDUOS.id)
        val lejos = incidentes.buscarDuplicados(-12.0600, -77.0800, CategoriasPiloto.VIAL.id)

        assertEquals(listOf("CVK-000124"), cerca.map { it.codigo })
        assertTrue(otraCategoria.isEmpty())
        assertTrue(lejos.isEmpty())
    }

    @Test
    fun marcarLeidasBajaElContadorDeLaBandeja() = runTest {
        auth.iniciarSesion("ana@unmsm.edu.pe", "secreto123")
        val bandeja = FakeNotificacionRepository(demo)
        assertEquals(2, bandeja.listar().count { !it.leida })

        bandeja.marcarLeida("n-1")
        assertEquals(1, bandeja.listar().count { !it.leida })

        bandeja.marcarTodasLeidas()
        assertEquals(0, bandeja.listar().count { !it.leida })
    }

    @Test
    fun laColaSoloMuestraLosEnviosDelUsuario() = runTest {
        val cola = FakeColaReportesRepository()
        fun envio(id: String, usuario: String) = ReportePendiente(id, usuario, TipoEnvio.NUEVO, null, 0.0, 0.0, 1, "Vial", "Bache profundo", emptyList())
        cola.encolar(envio("a", "u-1"))
        cola.encolar(envio("b", "u-2"))

        assertEquals(listOf("a"), cola.observar("u-1").first().map { it.clienteId })

        cola.actualizar("a") { it.copy(estado = EstadoEnvio.ERROR) }
        cola.reintentar("a")
        assertEquals(EstadoEnvio.PENDIENTE, cola.observarUno("a").first()?.estado)

        cola.descartar("a")
        assertNull(cola.observarUno("a").first())
    }

    // ---- Indicadores públicos (RF-14, ADR-23): el fake imita a la RPC; estas pruebas fijan lo que imita ----

    @Test
    fun losIndicadoresDeEjemploSoloPublicanLasCifrasDeUnaZonaConCincoIncidentesOMas() = runTest {
        // En la demo, los alrededores tienen 5 incidentes (uno rechazado, que también cuenta) y ninguno resuelto; el
        // campus, 4.
        val porZona = incidentes.indicadoresPublicos().associateBy { it.zona }

        assertEquals(
            CifrasZona(recibidos = 5, resueltos = 0, tiempoPromedioDias = null, pctDentroPlazo = null),
            porZona.getValue(ALREDEDORES).cifras,
        )
        assertTrue(porZona.getValue(CAMPUS).datosInsuficientes)
    }

    @Test
    fun conElQuintoIncidenteLaZonaPublicaSusCifrasYResolverEnElPlazoJustoCuentaComoDentro() = runTest {
        // En la demo todo se resuelve en 4 días (el tiempo promedio es esa constante). Un resuelto con plazo de
        // exactamente 4 días queda dentro, como `dias_resolucion <= plazo_objetivo_dias` en la RPC.
        resueltosEnElCampus(plazosDias = listOf(4))

        val campus = incidentes.indicadoresPublicos().single { it.zona == CAMPUS }

        assertEquals(CifrasZona(recibidos = 5, resueltos = 2, tiempoPromedioDias = 4.0, pctDentroPlazo = 100.0), campus.cifras)
    }

    @Test
    fun elPorcentajeDentroDelPlazoRedondeaLaMitadHaciaArribaComoPostgres() = runTest {
        // demo-087 está dentro (plazo de 10 días); 15 más con plazo de 3 quedan fuera: 1 de 16 es 6,25 %, que
        // `round(numeric, 1)` deja en 6,3 (el redondeo bancario daría 6,2).
        resueltosEnElCampus(plazosDias = List(15) { 3 })

        val campus = incidentes.indicadoresPublicos().single { it.zona == CAMPUS }

        assertEquals(6.3, campus.cifras?.pctDentroPlazo)
    }

    /** Copias resueltas de demo-087 (campus) con estos plazos, cada una con su id y su código. */
    private fun resueltosEnElCampus(plazosDias: List<Int>) {
        val resuelto = demo.incidentes.value.single { it.id == "demo-087" }
        val copias = plazosDias.mapIndexed { i, plazo ->
            resuelto.copy(
                id = "demo-${300 + i}",
                codigo = "CVK-000${300 + i}",
                categoria = resuelto.categoria.copy(plazoObjetivoDias = plazo),
            )
        }
        demo.incidentes.update { it + copias }
    }

    private companion object {
        const val CAMPUS = "Ciudad Universitaria UNMSM"
        const val ALREDEDORES = "Alrededores de la Ciudad Universitaria"
    }

    @Test
    fun elDemoAnunciaLaEntidadQueAtiendeComoLasReglasDelSeed() = runTest {
        // Como la RPC, exige sesión: reportar la exige.
        assertFailsWith<ErrorCivika.SesionRequerida> { incidentes.entidadQueAtiende(-12.0575, -77.0845, "vial") }
        auth.iniciarSesion("ana@unmsm.edu.pe", "secreto123")
        // Centro del campus, calle de enfrente y Plaza de Armas: los mismos puntos de supabase/tests/07 y 10.
        assertEquals(
            EntidadResumen("Universidad Nacional Mayor de San Marcos", "UNMSM"),
            incidentes.entidadQueAtiende(-12.0575, -77.0845, "agua"),
        )
        assertEquals("Sedapal", incidentes.entidadQueAtiende(-12.0560, -77.0960, "agua")?.nombreCorto)
        assertEquals(
            EntidadResumen("Servicio de Agua Potable y Alcantarillado de Lima (Sedapal)", "Sedapal"),
            incidentes.entidadQueAtiende(-12.0560, -77.0960, "agua"),
        )
        assertEquals(
            EntidadResumen("Municipalidad Metropolitana de Lima", "Municipalidad de Lima"),
            incidentes.entidadQueAtiende(-12.0560, -77.0960, "residuos"),
        )
        assertEquals(
            EntidadResumen("Pluz Energía Perú", "Pluz Energía"),
            incidentes.entidadQueAtiende(-12.0560, -77.0960, "alumbrado"),
        )
        assertEquals("Municipalidad de Lima", incidentes.entidadQueAtiende(-12.0560, -77.0960, "vial")?.nombreCorto)
        assertNull(incidentes.entidadQueAtiende(-12.0464, -77.0428, "vial"))
        assertNull(incidentes.entidadQueAtiende(-12.0575, -77.0845, "no_existe"))
    }

    @Test
    fun enElDemoLosDerivadosTraenElNombreCortoYLosEnRevisionNo() = runTest {
        val lista = incidentes.listar()

        assertEquals("UNMSM", lista.first { it.id == "demo-127" }.entidadCorta) // campus
        assertEquals("Municipalidad de Lima", lista.first { it.id == "demo-109" }.entidadCorta) // alrededores, residuos
        assertNull(lista.first { it.id == "demo-118" }.entidadCorta) // en revisión
        assertEquals("Municipalidad de Lima", incidentes.detalle("demo-109")?.incidente?.entidadCorta)
        assertEquals("Municipalidad Metropolitana de Lima", incidentes.detalle("demo-109")?.entidad)
    }

    @Test
    fun ningunaEntidadDelDemoSeLlamaSimulada() {
        val entidades = listOf(RuteoDemo.UNMSM, RuteoDemo.MUNICIPALIDAD, RuteoDemo.PLUZ, RuteoDemo.SEDAPAL)
        assertTrue(entidades.none { "simulad" in it.nombre.lowercase() })
    }

    @Test
    fun reportarEnElCampusDeEnElDemoLoDerivaALaUniversidad() = runTest {
        auth.iniciarSesion("ana@unmsm.edu.pe", "secreto123")
        val reportes = FakeReporteRepository(demo)

        val creado = reportes.crear(
            ReporteNuevo(
                clienteId = "c-campus",
                latitud = -12.0575,
                longitud = -77.0845,
                categoriaId = CategoriasPiloto.ALUMBRADO.id,
                descripcion = "Poste sin luz frente a la biblioteca",
                fotos = listOf("f.jpg"),
            ),
        )

        assertEquals("Universidad Nacional Mayor de San Marcos", creado.entidad)
        val incidente = incidentes.listar().first { it.id == creado.incidenteId }
        assertEquals("Ciudad Universitaria UNMSM", incidente.zona)
        assertEquals("UNMSM", incidente.entidadCorta)
    }

    @Test
    fun lasSieteCategoriasDelPilotoCoincidenConElSeed() {
        assertEquals(
            listOf("vial", "residuos", "accesibilidad", "alumbrado", "parques", "agua", "senalizacion"),
            CategoriasPiloto.todas.map { it.serviceCode },
        )
        assertEquals((1..7).toList(), CategoriasPiloto.todas.map { it.id })
        assertEquals(listOf(15, 5, 10, 7, 15, 3, 10), CategoriasPiloto.todas.map { it.plazoObjetivoDias })
    }
}

/** Koin elige los repositorios reales o los de ejemplo según haya configuración de Supabase. */
class SharedModuleTest {

    /** La copia sin conexión la aporta la app (Room); aquí, la de memoria. */
    private val conCache = module { single<CacheIncidentes> { FakeCacheIncidentes() } }

    @Test
    fun sinConfiguracionResuelveElFake() {
        val koin = koinApplication { modules(sharedModule, conCache) }.koin

        assertIs<FakeIncidenteRepository>(koin.get<Repositorios>().incidentes)
        assertIs<FakeAuthRepository>(koin.get<AuthRepository>())
        assertEquals(ModoApp.DEMOSTRACION, koin.get<ModoApp>())
    }

    @Test
    fun conConfiguracionResuelveElRepositorioReal() {
        val koin = koinApplication { modules(crearSharedModule(SupabaseConfig("http://127.0.0.1:54321", "clave")), conCache) }.koin

        // Solo se comprueba el tipo: no se hace ninguna llamada de red.
        assertIs<SupabaseIncidenteRepository>(koin.get<Repositorios>().incidentes)
        assertIs<SupabaseReporteRepository>(koin.get<Repositorios>().reportes)
        // Las pantallas reciben el real envuelto: un reporte creado avisa a Inicio, Mapa y Mis reportes.
        assertIs<ReportesQueAvisan>(koin.get<ReporteRepository>())
        assertIs<NominatimGeocodificador>(koin.get<Geocodificador>())
        assertEquals(ModoApp.REAL, koin.get<ModoApp>())
    }

    @Test
    fun lasPantallasRecibenLosIncidentesConLaCopiaSinConexion() {
        val koin = koinApplication { modules(sharedModule, conCache) }.koin

        assertIs<IncidentesConCache>(koin.get<IncidenteRepository>())
    }

    @Test
    fun enModoDemostracionLosRepositoriosCompartenLosMismosDatos() = runTest {
        val koin = koinApplication { modules(sharedModule, conCache) }.koin
        val usuario = Usuario("x", "Ana", "ana@unmsm.edu.pe")

        koin.get<AuthRepository>().iniciarSesion(usuario.correo, "secreto123")

        // Si cada Fake tuviera sus propios datos, «mis reportes» fallaría por falta de sesión.
        assertTrue(koin.get<IncidenteRepository>().misIncidentes().isNotEmpty())
    }

}
