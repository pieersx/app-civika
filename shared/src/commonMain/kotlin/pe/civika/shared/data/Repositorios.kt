package pe.civika.shared.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import pe.civika.shared.domain.Categoria
import pe.civika.shared.domain.DetalleIncidente
import pe.civika.shared.domain.EntidadResumen
import pe.civika.shared.domain.Estado
import pe.civika.shared.domain.EstadoSesion
import pe.civika.shared.domain.Incidente
import pe.civika.shared.domain.IndicadorPublico
import pe.civika.shared.domain.ListaPublica
import pe.civika.shared.domain.MiIncidente
import pe.civika.shared.domain.Notificacion
import pe.civika.shared.domain.PosibleDuplicado
import pe.civika.shared.domain.ReporteCreado
import pe.civika.shared.domain.ReporteNuevo
import pe.civika.shared.domain.ReportePendiente
import pe.civika.shared.domain.ResultadoRegistro
import pe.civika.shared.domain.ResumenPublico
import pe.civika.shared.sinFallar
import kotlin.time.Instant

// Los ViewModels solo conocen estas interfaces. Cada una tiene su implementación con supabase-kt y su `Fake…`.
// Todas las funciones lanzan `ErrorCivika` cuando algo falla.

/** Cuenta del ciudadano (RF-01). */
interface AuthRepository {
    val sesion: StateFlow<EstadoSesion>

    suspend fun iniciarSesion(correo: String, contrasena: String)

    /** Envía `nombre` y `version_politica` como metadata: el trigger crea el usuario y guarda el consentimiento. */
    suspend fun registrar(nombre: String, correo: String, contrasena: String, versionPolitica: String): ResultadoRegistro

    suspend fun recuperarContrasena(correo: String)

    /** Vuelve a enviar el enlace de confirmación de una cuenta recién creada («Revisa tu correo»). */
    suspend fun reenviarConfirmacion(correo: String)

    suspend fun cerrarSesion()

    suspend fun actualizarNombre(nombre: String)

    /** Ley 29733: anonimiza la cuenta y borra el acceso (`eliminar_mi_cuenta`). */
    suspend fun eliminarCuenta()
}

/** Incidentes públicos y lo que el ciudadano hace con ellos. */
interface IncidenteRepository {
    /** Hasta 200 incidentes públicos (sin los rechazados). Se puede llamar sin sesión. */
    suspend fun listar(): List<Incidente>

    /**
     * [listar] y su origen, con las [categorias] (vacías si fallan: la lista se muestra igual). Solo [IncidentesConCache]
     * puede responder sin red, con la última copia guardada.
     */
    suspend fun listarConOrigen(): ListaPublica =
        ListaPublica(listar(), categorias = sinFallar { categorias() }.orEmpty())

    suspend fun categorias(): List<Categoria>

    suspend fun resumen(): ResumenPublico

    /** Una fila por Zona, con las mismas cifras que el panel de moderación (RF-14). Se puede llamar sin sesión. */
    suspend fun indicadoresPublicos(): List<IndicadorPublico>

    /** `null` si el incidente no existe o no es visible para quien pregunta. */
    suspend fun detalle(incidenteId: String): DetalleIncidente?

    suspend fun misIncidentes(): List<MiIncidente>

    /**
     * URL firmadas de las miniaturas ([Incidente.fotoPortada]) con el JWT de quien pregunta (ADR-19), por ruta. Firma
     * en una sola llamada las que no tenga en memoria y reutiliza las demás hasta poco antes de que venzan. Se puede
     * llamar sin sesión. Nunca lanza: las que no se pudieron firmar no aparecen (la tarjeta muestra el ícono).
     */
    suspend fun urlsDePortadas(rutas: Collection<String>): Map<String, String>

    suspend fun buscarDuplicados(latitud: Double, longitud: Double, categoriaId: Int): List<PosibleDuplicado>

    /**
     * «Lo atenderá: X» antes de enviar (ADR-26): la entidad a la que `crear_reporte` derivaría un reporte de la
     * categoría [serviceCode] en ese punto. `null` si el punto está fuera de la zona piloto, la categoría no existe o
     * está inactiva, o no hay regla de ruteo (el reporte irá a moderación). Exige sesión. No sabe de la ubicación
     * simulada: esos reportes van a moderación aunque haya entidad.
     */
    suspend fun entidadQueAtiende(latitud: Double, longitud: Double, serviceCode: String): EntidadResumen?

    /** Idempotente. Devuelve el incidente apoyado; `fotos` son rutas ya subidas al bucket. */
    suspend fun apoyar(clienteId: String, incidenteId: String, fotos: List<String> = emptyList()): ReporteCreado

    suspend fun retirarApoyo(incidenteId: String)

    /** Devuelve `true` si con esta denuncia el incidente pasó a revisión (RF-16). */
    suspend fun denunciar(incidenteId: String, motivo: String): Boolean

    /** «¿Sigue arreglado?». Devuelve el estado en que quedó el incidente (puede reabrirse). */
    suspend fun verificarResolucion(incidenteId: String, sigueResuelto: Boolean): Estado
}

/** Las URL de las portadas de [incidentes] en un solo lote ([IncidenteRepository.urlsDePortadas]). Nunca lanza. */
suspend fun IncidenteRepository.urlsDePortadasDe(incidentes: List<Incidente>): Map<String, String> {
    val rutas = incidentes.mapNotNull { it.fotoPortada }
    return if (rutas.isEmpty()) emptyMap() else sinFallar { urlsDePortadas(rutas) }.orEmpty()
}

/**
 * Copia de los datos públicos de la última carga con red, para mostrarlos sin señal (RNF-11, ADR-24). Guarda solo lo
 * que cualquiera ve sin cuenta: nunca el detalle, las fotos ni datos del ciudadano. En Android la implementa Room.
 */
interface CacheIncidentes {
    /** Reemplaza entera la lista guardada. */
    suspend fun guardarIncidentes(incidentes: List<Incidente>, guardadaEn: Instant)

    /** La última lista guardada con su fecha, o `null` si no hay ninguna (una lista vacía cuenta como ninguna). */
    suspend fun leerIncidentes(): ListaPublica?

    /** Reemplaza enteras las categorías guardadas. */
    suspend fun guardarCategorias(categorias: List<Categoria>)

    /** Vacía si nunca se guardaron. */
    suspend fun leerCategorias(): List<Categoria>
}

/** Envío al servidor. La app nunca lo llama directo desde una pantalla: pasa por [ColaReportesRepository]. */
interface ReporteRepository {
    /** Sube un JPEG a `fotos/{uid}/…` y devuelve su ruta. Reintentar la misma foto no falla. */
    suspend fun subirFoto(clienteId: String, indice: Int, jpeg: ByteArray): String

    suspend fun crear(reporte: ReporteNuevo): ReporteCreado
}

/** Cola local de envíos (RF-15, ADR-6). En Android la implementa Room + WorkManager. */
interface ColaReportesRepository {
    fun observar(usuarioId: String): Flow<List<ReportePendiente>>

    fun observarUno(clienteId: String): Flow<ReportePendiente?>

    /** Guarda el envío y programa la sincronización. */
    suspend fun encolar(reporte: ReportePendiente)

    suspend fun reintentar(clienteId: String)

    /** Borra el envío y sus fotos locales. */
    suspend fun descartar(clienteId: String)
}

/** Bandeja de avisos (RF-11) y registro del dispositivo para el push. */
interface NotificacionRepository {
    suspend fun listar(): List<Notificacion>

    suspend fun marcarLeida(id: String)

    suspend fun marcarTodasLeidas()

    suspend fun registrarDispositivo(token: String)

    suspend fun eliminarDispositivo(token: String)
}

/** Dirección aproximada de un punto (Nominatim, ADR-3). Nunca lanza: si falla, devuelve `null`. */
fun interface Geocodificador {
    suspend fun direccionAproximada(latitud: Double, longitud: Double): String?
}
