package pe.civika.app.e2e

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import pe.civika.app.device.Conectividad
import pe.civika.shared.data.AuthRepository
import pe.civika.shared.data.Geocodificador
import pe.civika.shared.data.IncidenteRepository
import pe.civika.shared.data.NotificacionRepository
import pe.civika.shared.data.ReporteRepository
import pe.civika.shared.domain.ErrorCivika
import pe.civika.shared.domain.EstadoSesion
import pe.civika.shared.domain.ReporteNuevo
import pe.civika.shared.domain.ResultadoRegistro

/**
 * Señal del celular en las pruebas E2E. Sin red, todo lo que en la app real pasaría por Supabase lanza
 * [ErrorCivika.SinConexion], como lo traducen los repositorios reales, y la cola espera a que vuelva la señal. También
 * es la [Conectividad] que ven las pantallas: al [restablecer], Inicio y el mapa recargan solos.
 */
class RedSimulada : Conectividad {
    private val _conectada = MutableStateFlow(true)
    override val conectada: StateFlow<Boolean> = _conectada.asStateFlow()

    /** Modo avión. */
    fun cortar() {
        _conectada.value = false
    }

    fun restablecer() {
        _conectada.value = true
    }

    /** Hace la operación solo si hay señal. */
    suspend fun <T> exigir(operacion: suspend () -> T): T {
        if (!_conectada.value) throw ErrorCivika.SinConexion()
        return operacion()
    }
}

// Los decoradores no usan `by real` a propósito: si un repositorio gana una operación nueva, el compilador obliga a
// decidir aquí si necesita red (casi siempre sí: envuélvela con `red.exigir { … }`).

class AuthConRed(private val real: AuthRepository, private val red: RedSimulada) : AuthRepository {
    override val sesion: StateFlow<EstadoSesion> get() = real.sesion

    override suspend fun iniciarSesion(correo: String, contrasena: String) = red.exigir { real.iniciarSesion(correo, contrasena) }

    override suspend fun registrar(nombre: String, correo: String, contrasena: String, versionPolitica: String): ResultadoRegistro =
        red.exigir { real.registrar(nombre, correo, contrasena, versionPolitica) }

    override suspend fun recuperarContrasena(correo: String) = red.exigir { real.recuperarContrasena(correo) }

    override suspend fun reenviarConfirmacion(correo: String) = red.exigir { real.reenviarConfirmacion(correo) }

    override suspend fun actualizarNombre(nombre: String) = red.exigir { real.actualizarNombre(nombre) }

    override suspend fun eliminarCuenta() = red.exigir { real.eliminarCuenta() }

    /** Cerrar sesión no necesita red: la sesión local se borra igual. */
    override suspend fun cerrarSesion() = real.cerrarSesion()
}

/**
 * Como `SupabaseIncidenteRepository`, también `categorias()` necesita red: el repositorio real las vuelve a pedir
 * cada vez. Sin señal, la lista y las categorías las da la copia de `IncidentesConCache`, que va encima (ADR-24).
 */
/** [actual] se consulta en cada llamada: una prueba puede cambiar el repositorio después de que Koin armó la app. */
class IncidentesConRed(private val actual: () -> IncidenteRepository, private val red: RedSimulada) : IncidenteRepository {
    private val real: IncidenteRepository get() = actual()

    override suspend fun listar() = red.exigir { real.listar() }

    override suspend fun categorias() = red.exigir { real.categorias() }

    override suspend fun resumen() = red.exigir { real.resumen() }

    override suspend fun indicadoresPublicos() = red.exigir { real.indicadoresPublicos() }

    override suspend fun detalle(incidenteId: String) = red.exigir { real.detalle(incidenteId) }

    override suspend fun misIncidentes() = red.exigir { real.misIncidentes() }

    /** Sin red no hay miniaturas, pero tampoco error: la tarjeta muestra el ícono de la categoría. */
    override suspend fun urlsDePortadas(rutas: Collection<String>) =
        if (red.conectada.value) real.urlsDePortadas(rutas) else emptyMap()

    override suspend fun buscarDuplicados(latitud: Double, longitud: Double, categoriaId: Int) =
        red.exigir { real.buscarDuplicados(latitud, longitud, categoriaId) }

    override suspend fun entidadQueAtiende(latitud: Double, longitud: Double, serviceCode: String) =
        red.exigir { real.entidadQueAtiende(latitud, longitud, serviceCode) }

    override suspend fun apoyar(clienteId: String, incidenteId: String, fotos: List<String>) =
        red.exigir { real.apoyar(clienteId, incidenteId, fotos) }

    override suspend fun retirarApoyo(incidenteId: String) = red.exigir { real.retirarApoyo(incidenteId) }

    override suspend fun denunciar(incidenteId: String, motivo: String) = red.exigir { real.denunciar(incidenteId, motivo) }

    override suspend fun verificarResolucion(incidenteId: String, sigueResuelto: Boolean) =
        red.exigir { real.verificarResolucion(incidenteId, sigueResuelto) }
}

class ReportesConRed(private val real: ReporteRepository, private val red: RedSimulada) : ReporteRepository {
    override suspend fun subirFoto(clienteId: String, indice: Int, jpeg: ByteArray) =
        red.exigir { real.subirFoto(clienteId, indice, jpeg) }

    override suspend fun crear(reporte: ReporteNuevo) = red.exigir { real.crear(reporte) }
}

/** Como `NominatimGeocodificador`: sin red no lanza, devuelve `null`. */
class GeocodificadorConRed(private val real: Geocodificador, private val red: RedSimulada) : Geocodificador {
    override suspend fun direccionAproximada(latitud: Double, longitud: Double): String? =
        if (red.conectada.value) real.direccionAproximada(latitud, longitud) else null
}

class NotificacionesConRed(private val real: NotificacionRepository, private val red: RedSimulada) : NotificacionRepository {
    override suspend fun listar() = red.exigir { real.listar() }

    override suspend fun marcarLeida(id: String) = red.exigir { real.marcarLeida(id) }

    override suspend fun marcarTodasLeidas() = red.exigir { real.marcarTodasLeidas() }

    override suspend fun registrarDispositivo(token: String) = red.exigir { real.registrarDispositivo(token) }

    override suspend fun eliminarDispositivo(token: String) = red.exigir { real.eliminarDispositivo(token) }
}
