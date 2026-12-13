package pe.civika.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import pe.civika.app.device.AjustesApp
import pe.civika.app.device.AlmacenFotos
import pe.civika.app.device.ClasificadorImagen
import pe.civika.app.device.Conectividad
import pe.civika.app.device.TokenDispositivo
import pe.civika.app.device.UbicacionObtenida
import pe.civika.app.device.UbicacionProvider
import pe.civika.app.ui.theme.ModoTema
import pe.civika.app.widget.ActualizadorWidget
import pe.civika.shared.data.CambiosIncidentesEnMemoria
import pe.civika.shared.data.DatosDemo
import pe.civika.shared.data.FakeAuthRepository
import pe.civika.shared.data.FakeColaReportesRepository
import pe.civika.shared.data.FakeIncidenteRepository
import pe.civika.shared.data.FakeNotificacionRepository
import pe.civika.shared.data.IncidenteRepository
import pe.civika.shared.domain.CategoriasPiloto
import pe.civika.shared.domain.Incidente
import pe.civika.shared.domain.ReporteNuevo
import pe.civika.shared.domain.ListaPublica
import pe.civika.shared.domain.MiIncidente
import pe.civika.shared.domain.EtiquetaImagen
import pe.civika.shared.domain.Usuario
import pe.civika.shared.domain.ZonaPiloto
import kotlin.test.AfterTest

/**
 * Los ViewModels usan `viewModelScope` (Main): en las pruebas Main es inmediato y los fakes no esperan.
 * Main se instala en el constructor, que corre antes que los inicializadores de la subclase: así un ViewModel creado
 * en una propiedad ya lanza su `init` en el dispatcher de prueba (con `@BeforeTest` llegaba tarde y era intermitente).
 */
@OptIn(ExperimentalCoroutinesApi::class)
abstract class PruebaViewModel {
    init {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun restaurarMain() = Dispatchers.resetMain()
}

/** Un mundo de ejemplo completo: repositorios que comparten datos, con o sin sesión iniciada. */
class Mundo(sesion: Boolean = true) {
    val usuario = Usuario("usuario-demo", "Ana Pérez", "ana@unmsm.edu.pe")
    val demo = DatosDemo()
    val auth = FakeAuthRepository(demo, sesionInicial = usuario.takeIf { sesion })
    val incidentes = FakeIncidenteRepository(demo)
    val notificaciones = FakeNotificacionRepository(demo)
    val cola = FakeColaReportesRepository()
    val fotos = FakeAlmacenFotos()
    val clasificador = FakeClasificadorImagen()
    val conectividad = FakeConectividad()
    val cambios = CambiosIncidentesEnMemoria()

    /** El GPS responde con el centro de la zona piloto, como en los E2E. */
    val ubicacion = FakeUbicacion(UbicacionObtenida(ZonaPiloto.centro.latitud, ZonaPiloto.centro.longitud, simulada = false))
}

/** Un reporte nuevo en el centro de la zona piloto, para crearlo con `FakeReporteRepository` (exige sesión). */
fun reporteDeResiduos(clienteId: String = "nuevo-1") = ReporteNuevo(
    clienteId = clienteId,
    latitud = ZonaPiloto.centro.latitud,
    longitud = ZonaPiloto.centro.longitud,
    categoriaId = CategoriasPiloto.RESIDUOS.id,
    descripcion = "Bolsas de basura rotas junto a la puerta 3",
    fotos = listOf("usuario-demo/$clienteId-0.jpg"),
)

suspend fun <T> Flow<T>.primeroQue(condicion: (T) -> Boolean): T = first(condicion)

/** Cuenta cuántas veces se pidió redibujar el widget de la pantalla de inicio. */
class FakeActualizadorWidget : ActualizadorWidget {
    @Volatile var veces = 0
        private set

    override fun actualizar() {
        veces++
    }
}

class FakeAlmacenFotos : AlmacenFotos {
    val guardadas = mutableListOf<String>()
    var fallar = false
    private var siguiente = 0

    override suspend fun guardar(origen: String, clienteId: String): String? {
        if (fallar) return null
        // Como en el celular, cada foto tiene su propio archivo: una ruta no se reutiliza al borrar otra.
        return "/reportes/$clienteId/${siguiente++}.jpg".also { guardadas += it }
    }

    override fun existe(ruta: String) = ruta in guardadas

    override suspend fun borrar(ruta: String) {
        guardadas -= ruta
    }

    override suspend fun borrarCarpeta(clienteId: String) {
        guardadas.removeAll { it.startsWith("/reportes/$clienteId/") }
    }

    override suspend fun leer(ruta: String): ByteArray? = if (existe(ruta)) ByteArray(8) else null
}

/** Responde siempre con [etiquetas]; anota qué fotos se le pidieron clasificar. */
class FakeClasificadorImagen(var etiquetas: List<EtiquetaImagen> = emptyList()) : ClasificadorImagen {
    val clasificadas = mutableListOf<String>()
    var fallar = false

    override suspend fun etiquetar(ruta: String): List<EtiquetaImagen> {
        clasificadas += ruta
        if (fallar) throw IllegalStateException("El clasificador falló")
        return etiquetas
    }
}

/** La señal del celular: el test la corta y la restablece. */
class FakeConectividad(conectada: Boolean = true) : Conectividad {
    override val conectada = MutableStateFlow(conectada)
}

class FakeUbicacion(var resultado: UbicacionObtenida?) : UbicacionProvider {
    override suspend fun ubicacionActual() = resultado
}

class FakeToken(var token: String? = "token-de-prueba-0123456789") : TokenDispositivo {
    override suspend fun actual() = token
}

class FakeAjustes : AjustesApp {
    private val _tema = MutableStateFlow(ModoTema.SISTEMA)
    private val _preguntadas = MutableStateFlow(false)
    override val tema: Flow<ModoTema> = _tema
    override val notificacionesPreguntadas: Flow<Boolean> = _preguntadas

    override suspend fun cambiarTema(modo: ModoTema) {
        _tema.value = modo
    }

    override suspend fun marcarNotificacionesPreguntadas() {
        _preguntadas.value = true
    }
}

/**
 * Los incidentes de ejemplo con foto de portada (salvo los de [sinFoto]) y un fake que las «firma»: las pruebas ven
 * cuántos lotes se pidieron y con qué rutas.
 */
class RepoConPortadas(
    demo: DatosDemo,
    private val sinFoto: Set<String> = emptySet(),
    private val fake: FakeIncidenteRepository = FakeIncidenteRepository(demo, firmarPortada = { "https://firmada/$it" }),
) : IncidenteRepository by fake {

    val lotes: List<List<String>> get() = fake.lotesDePortadas

    private fun Incidente.conPortada() = if (id in sinFoto) this else copy(fotoPortada = rutaDe(id))

    override suspend fun listar(): List<Incidente> = fake.listar().map { it.conPortada() }

    override suspend fun listarConOrigen(): ListaPublica =
        fake.listarConOrigen().let { lista -> lista.copy(incidentes = lista.incidentes.map { it.conPortada() }) }

    override suspend fun misIncidentes(): List<MiIncidente> =
        fake.misIncidentes().map { it.copy(incidente = it.incidente.conPortada()) }

    companion object {
        fun rutaDe(incidenteId: String) = "uid-autor/$incidenteId/0.jpg"
    }
}
