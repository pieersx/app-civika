package pe.civika.shared.data

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import pe.civika.shared.domain.Categoria
import pe.civika.shared.domain.CifrasZona
import pe.civika.shared.domain.CategoriasPiloto
import pe.civika.shared.domain.ComentarioPublico
import pe.civika.shared.domain.DetalleIncidente
import pe.civika.shared.domain.EntidadResumen
import pe.civika.shared.domain.ErrorCivika
import pe.civika.shared.domain.Estado
import pe.civika.shared.domain.EstadoEnvio
import pe.civika.shared.domain.EstadoSesion
import pe.civika.shared.domain.EventoHistorial
import pe.civika.shared.domain.FAMILIAS_POR_ATENDER
import pe.civika.shared.domain.Incidente
import pe.civika.shared.domain.IndicadorPublico
import pe.civika.shared.domain.ListaPublica
import pe.civika.shared.domain.MiIncidente
import pe.civika.shared.domain.Notificacion
import pe.civika.shared.domain.PosibleDuplicado
import pe.civika.shared.domain.Relacion
import pe.civika.shared.domain.ReporteCreado
import pe.civika.shared.domain.ReporteNuevo
import pe.civika.shared.domain.ReportePendiente
import pe.civika.shared.domain.ResultadoRegistro
import pe.civika.shared.domain.ResumenPublico
import pe.civika.shared.domain.TipoNotificacion
import pe.civika.shared.domain.Usuario
import pe.civika.shared.domain.ZonaPiloto
import pe.civika.shared.domain.distanciaMetros
import pe.civika.shared.domain.usuario
import kotlin.math.roundToLong
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

// Repositorios de ejemplo: sirven para las pruebas y para el «modo demostración» de la app (sin Supabase).
// Comparten un mismo [DatosDemo] para que reportar, apoyar y «mis reportes» sean coherentes entre pantallas.

/** Estado en memoria del modo demostración. Se pierde al cerrar la app. */
class DatosDemo(val ahora: () -> Instant = { Clock.System.now() }) {
    internal val usuario = MutableStateFlow<Usuario?>(null)
    internal val incidentes = MutableStateFlow(incidentesIniciales())
    internal val apoyados = MutableStateFlow(setOf("demo-109"))
    internal val propios = MutableStateFlow(setOf("demo-087"))
    internal val verificaciones = MutableStateFlow(mapOf<String, Boolean>())
    internal val notificaciones = MutableStateFlow(notificacionesIniciales())
    internal val dispositivos = MutableStateFlow(setOf<String>())
    internal val fotosSubidas = MutableStateFlow(setOf<String>())
    internal var siguienteCodigo = 132

    private fun incidente(
        numero: Int,
        titulo: String,
        categoria: Categoria,
        estado: Estado,
        apoyos: Int,
        dias: Int,
        zona: String,
        lat: Double,
        lon: Double,
    ) = Incidente(
        id = "demo-" + numero.toString().padStart(3, '0'),
        codigo = "CVK-" + numero.toString().padStart(6, '0'),
        titulo = titulo,
        categoria = categoria,
        estado = estado,
        apoyos = apoyos,
        diasAbierto = dias,
        zona = zona,
        latitud = lat,
        longitud = lon,
        creadoEn = ahora() - dias.days,
        entidadCorta = entidadDemo(zona, categoria, estado)?.nombreCorto,
    )

    private fun incidentesIniciales(): List<Incidente> {
        val campus = RuteoDemo.CAMPUS
        val alrededores = RuteoDemo.ALREDEDORES
        return listOf(
            incidente(124, "Bache profundo en la pista", CategoriasPiloto.VIAL, Estado.DERIVADO, 25, 3, alrededores, -12.0512, -77.0853),
            incidente(118, "Vereda sin rampa en el cruce", CategoriasPiloto.ACCESIBILIDAD, Estado.EN_REVISION, 11, 1, campus, -12.0561, -77.0843),
            incidente(109, "Basura acumulada en la esquina", CategoriasPiloto.RESIDUOS, Estado.EN_ATENCION, 15, 7, alrededores, -12.0641, -77.0812),
            incidente(102, "Pista hundida frente al mercado", CategoriasPiloto.VIAL, Estado.EN_ATENCION, 9, 6, alrededores, -12.0498, -77.0791),
            incidente(131, "Contenedor desbordado", CategoriasPiloto.RESIDUOS, Estado.REPORTADO, 4, 0, campus, -12.0584, -77.0871),
            incidente(87, "Rampa bloqueada por un poste", CategoriasPiloto.ACCESIBILIDAD, Estado.RESUELTO, 18, 9, campus, -12.0601, -77.0826),
            incidente(90, "Hueco grande en la avenida", CategoriasPiloto.VIAL, Estado.RECHAZADO, 0, 4, alrededores, -12.0655, -77.0902),
            incidente(127, "Vereda rota junto al paradero", CategoriasPiloto.VIAL, Estado.DERIVADO, 6, 2, campus, -12.0547, -77.0877),
            incidente(129, "Desmonte en la berma central", CategoriasPiloto.RESIDUOS, Estado.DERIVADO, 2, 6, alrededores, -12.0489, -77.0935),
        )
    }

    private fun notificacionesIniciales(): List<Notificacion> = listOf(
        Notificacion("n-1", TipoNotificacion.ESTADO, Estado.EN_ATENCION, false, ahora() - 3.hours, "demo-109", "CVK-000109", "Basura acumulada en la esquina"),
        Notificacion("n-2", TipoNotificacion.COMENTARIO, null, false, ahora() - 1.days, "demo-109", "CVK-000109", "Basura acumulada en la esquina"),
        Notificacion("n-3", TipoNotificacion.ESTADO, Estado.RESUELTO, true, ahora() - 2.days, "demo-087", "CVK-000087", "Rampa bloqueada por un poste"),
    )

    internal fun exigirUsuario(): Usuario = usuario.value ?: throw ErrorCivika.SesionRequerida()
}

/** En el modo demostración cualquier correo y contraseña válidos inician sesión. */
class FakeAuthRepository(
    private val demo: DatosDemo = DatosDemo(),
    private val demoraMs: Long = 0,
    sesionInicial: Usuario? = null,
) : AuthRepository {

    private val _sesion = MutableStateFlow<EstadoSesion>(
        sesionInicial?.let { EstadoSesion.Activa(it) } ?: EstadoSesion.SinSesion,
    )
    override val sesion: StateFlow<EstadoSesion> = _sesion.asStateFlow()

    init {
        demo.usuario.value = sesionInicial
    }

    override suspend fun iniciarSesion(correo: String, contrasena: String) {
        delay(demoraMs)
        if (contrasena == CONTRASENA_INCORRECTA) throw ErrorCivika.CredencialesInvalidas()
        entrar(Usuario(ID_DEMO, nombreDesde(correo), correo.trim()))
    }

    override suspend fun registrar(
        nombre: String,
        correo: String,
        contrasena: String,
        versionPolitica: String,
    ): ResultadoRegistro {
        delay(demoraMs)
        if (correo.trim() == CORREO_YA_REGISTRADO) throw ErrorCivika.CorreoYaRegistrado()
        if (correo.trim().startsWith(PREFIJO_CONFIRMAR)) return ResultadoRegistro.CONFIRMAR_CORREO
        entrar(Usuario(ID_DEMO, nombre.trim(), correo.trim()))
        return ResultadoRegistro.SESION_INICIADA
    }

    override suspend fun recuperarContrasena(correo: String) {
        delay(demoraMs)
    }

    /** Los correos a los que se reenvió el enlace de confirmación, para las pruebas. */
    val confirmacionesReenviadas = mutableListOf<String>()

    override suspend fun reenviarConfirmacion(correo: String) {
        delay(demoraMs)
        confirmacionesReenviadas += correo.trim()
    }

    override suspend fun cerrarSesion() {
        demo.usuario.value = null
        _sesion.value = EstadoSesion.SinSesion
    }

    override suspend fun actualizarNombre(nombre: String) {
        delay(demoraMs)
        val actual = demo.exigirUsuario()
        entrar(actual.copy(nombre = nombre.trim()))
    }

    override suspend fun eliminarCuenta() {
        delay(demoraMs)
        demo.exigirUsuario()
        cerrarSesion()
    }

    private fun entrar(usuario: Usuario) {
        demo.usuario.value = usuario
        _sesion.value = EstadoSesion.Activa(usuario)
    }

    private fun nombreDesde(correo: String): String =
        correo.substringBefore('@').replace('.', ' ').replaceFirstChar { it.uppercase() }.ifBlank { "Ciudadano" }

    companion object {
        const val ID_DEMO = "usuario-demo"
        const val CONTRASENA_INCORRECTA = "incorrecta"
        const val CORREO_YA_REGISTRADO = "ya@existe.pe"
        const val PREFIJO_CONFIRMAR = "confirmar"
    }
}

/** La entidad de lo vial en los alrededores; es la misma que el seed (supabase/seed.sql). */
const val ENTIDAD_PILOTO = "Municipalidad Metropolitana de Lima"

/**
 * Zonas, entidades y reglas de ruteo del modo demostración: las mismas de `supabase/seed.sql` (las instituciones
 * reales responsables, sin convenio con Cívika: ADR-12). El campus se aproxima
 * con el rectángulo que envuelve su contorno; en el servidor decide el polígono (`ST_Covers`).
 */
object RuteoDemo {
    const val CAMPUS = "Ciudad Universitaria UNMSM"
    const val ALREDEDORES = "Alrededores de la Ciudad Universitaria"

    val UNMSM = EntidadResumen("Universidad Nacional Mayor de San Marcos", "UNMSM")
    val MUNICIPALIDAD = EntidadResumen(ENTIDAD_PILOTO, "Municipalidad de Lima")
    val PLUZ = EntidadResumen("Pluz Energía Perú", "Pluz Energía")
    val SEDAPAL = EntidadResumen("Servicio de Agua Potable y Alcantarillado de Lima (Sedapal)", "Sedapal")

    private val campusLat = -12.061418..-12.051478
    private val campusLon = -77.088412..-77.079259

    /** `null` fuera de la zona piloto. */
    fun zona(latitud: Double, longitud: Double): String? = when {
        !ZonaPiloto.contiene(latitud, longitud) -> null
        latitud in campusLat && longitud in campusLon -> CAMPUS
        else -> ALREDEDORES
    }

    /** `null` si la Zona o la categoría no existen o no están activas. */
    fun entidad(zona: String?, serviceCode: String): EntidadResumen? {
        if (CategoriasPiloto.todas.none { it.serviceCode == serviceCode && it.activa }) return null
        return when (zona) {
            CAMPUS -> UNMSM
            ALREDEDORES -> when (serviceCode) {
                "alumbrado" -> PLUZ
                "agua" -> SEDAPAL
                else -> MUNICIPALIDAD
            }
            else -> null
        }
    }
}

/** Como en el servidor: solo tiene entidad lo que ya se derivó (derivado, en atención o resuelto). */
private fun entidadDemo(zona: String, categoria: Categoria, estado: Estado): EntidadResumen? =
    RuteoDemo.entidad(zona, categoria.serviceCode)
        .takeIf { estado in setOf(Estado.DERIVADO, Estado.EN_ATENCION, Estado.RESUELTO) }

/** En el modo demostración un incidente resuelto tardó estos días: lo usan el historial y los indicadores. */
private const val DIAS_RESOLUCION_DEMO = 4

/** Igual que `indicadores_publicos`: con menos incidentes la Zona no publica cifras. */
private const val UMBRAL_INDICADORES = 5

/** Datos de ejemplo de la zona piloto para avanzar sin backend y para las pruebas. */
class FakeIncidenteRepository(
    private val demo: DatosDemo = DatosDemo(),
    private val demoraMs: Long = 0,
    /**
     * «Firma» la ruta de una portada; `null` si no se puede. Los datos de ejemplo no traen fotos, así que por defecto
     * no firma ninguna y las tarjetas muestran el ícono de la categoría.
     */
    private val firmarPortada: (String) -> String? = { null },
) : IncidenteRepository {

    /** Cada lote que se mandó a firmar, en orden: así las pruebas ven que se firma en lote y que se reutiliza. */
    val lotesDePortadas: List<List<String>> get() = lotes.toList()

    private val lotes = mutableListOf<List<String>>()

    private val portadas = UrlsFirmadas(10.minutes, 1.minutes, ahora = demo.ahora) { rutas ->
        lotes += rutas
        rutas.mapNotNull { ruta -> firmarPortada(ruta)?.let { ruta to it } }.toMap()
    }

    /** Como la RPC pública: los rechazados no aparecen. */
    override suspend fun listar(): List<Incidente> {
        delay(demoraMs)
        return demo.incidentes.value.filter { it.estado != Estado.RECHAZADO }
    }

    /** Todos, también los rechazados: para las pruebas del dominio. */
    fun todos(): List<Incidente> = demo.incidentes.value

    override suspend fun categorias(): List<Categoria> = CategoriasPiloto.todas

    override suspend fun resumen(): ResumenPublico {
        delay(demoraMs)
        val todos = demo.incidentes.value
        return ResumenPublico(
            abiertos = todos.count { it.estado in setOf(Estado.REPORTADO, Estado.EN_REVISION, Estado.DERIVADO) },
            enAtencion = todos.count { it.estado == Estado.EN_ATENCION },
            resueltos30d = todos.count { it.estado == Estado.RESUELTO },
        )
    }

    /**
     * Como `indicadores_publicos`: rechazados incluidos y sin cifras por debajo de 5 incidentes (ADR-23). Los datos de
     * ejemplo tienen menos de 90 días y ninguna Zona vacía, así que no hace falta la ventana ni el resto de Zonas.
     */
    override suspend fun indicadoresPublicos(): List<IndicadorPublico> {
        delay(demoraMs)
        return demo.incidentes.value.groupBy { it.zona }.entries.sortedBy { it.key }.map { (zona, incidentes) ->
            val resueltos = incidentes.filter { it.estado == Estado.RESUELTO }
            val cifras = CifrasZona(
                recibidos = incidentes.size,
                resueltos = resueltos.size,
                tiempoPromedioDias = DIAS_RESOLUCION_DEMO.toDouble().takeIf { resueltos.isNotEmpty() },
                pctDentroPlazo = resueltos.takeIf { it.isNotEmpty() }?.let { lista ->
                    val dentro = lista.count { DIAS_RESOLUCION_DEMO <= it.categoria.plazoObjetivoDias }
                    // Mitad hacia arriba, como `round(numeric, 1)` de PostgreSQL con valores positivos.
                    (1000.0 * dentro / lista.size).roundToLong() / 10.0
                },
            )
            IndicadorPublico(zona, cifras.takeIf { incidentes.size >= UMBRAL_INDICADORES })
        }
    }

    override suspend fun detalle(incidenteId: String): DetalleIncidente? {
        delay(demoraMs)
        val incidente = demo.incidentes.value.firstOrNull { it.id == incidenteId } ?: return null
        val conSesion = demo.usuario.value != null
        val esMio = conSesion && incidenteId in demo.propios.value
        if (incidente.estado == Estado.RECHAZADO && !esMio) return null
        val creado = incidente.creadoEn ?: demo.ahora()
        val entidad = entidadDemo(incidente.zona, incidente.categoria, incidente.estado)
        val historial = buildList {
            // Como crear_reporte: el primer paso es «derivado» o «en revisión» (el demo también tiene un «reportado»).
            val primero = when (incidente.estado) {
                Estado.EN_REVISION, Estado.REPORTADO -> incidente.estado
                else -> Estado.DERIVADO
            }
            add(EventoHistorial(primero, creado))
            if (incidente.estado in setOf(Estado.EN_ATENCION, Estado.RESUELTO)) add(EventoHistorial(Estado.EN_ATENCION, creado + 1.days))
            if (incidente.estado == Estado.RESUELTO) add(EventoHistorial(Estado.RESUELTO, creado + DIAS_RESOLUCION_DEMO.days))
            if (incidente.estado == Estado.RECHAZADO) add(EventoHistorial(Estado.RECHAZADO, creado + 1.days))
        }
        return DetalleIncidente(
            incidente = incidente,
            descripcion = incidente.titulo + ". Lleva varios días así y dificulta el paso de los vecinos.",
            entidad = entidad?.nombre,
            yoApoyo = conSesion && incidenteId in demo.apoyados.value,
            esMio = esMio,
            miVerificacion = if (conSesion) demo.verificaciones.value[incidenteId] else null,
            motivoRechazo = "No corresponde a un problema de la vía pública.".takeIf { incidente.estado == Estado.RECHAZADO },
            fotos = emptyList(),
            historial = historial,
            comentarios = if (incidente.estado in setOf(Estado.EN_ATENCION, Estado.RESUELTO)) {
                listOf(ComentarioPublico("Una cuadrilla ya está trabajando en el lugar.", creado + 1.days + 2.hours))
            } else {
                emptyList()
            },
        )
    }

    override suspend fun misIncidentes(): List<MiIncidente> {
        delay(demoraMs)
        demo.exigirUsuario()
        val propios = demo.propios.value
        val apoyados = demo.apoyados.value
        return demo.incidentes.value
            .filter { it.id in propios || (it.id in apoyados && it.estado != Estado.RECHAZADO) }
            .map { MiIncidente(it, if (it.id in propios) Relacion.AUTOR else Relacion.APOYO, it.creadoEn) }
            .sortedByDescending { it.desde }
    }

    override suspend fun urlsDePortadas(rutas: Collection<String>): Map<String, String> {
        delay(demoraMs)
        return portadas.urls(rutas)
    }

    override suspend fun buscarDuplicados(latitud: Double, longitud: Double, categoriaId: Int): List<PosibleDuplicado> {
        delay(demoraMs)
        demo.exigirUsuario()
        val categoria = CategoriasPiloto.todas.firstOrNull { it.id == categoriaId }
            ?: throw ErrorCivika.DatosInvalidos("Categoría inexistente o inactiva")
        return demo.incidentes.value
            .filter { it.categoria.id == categoriaId && it.estado.familia in FAMILIAS_POR_ATENDER }
            .mapNotNull { incidente ->
                val lat = incidente.latitud ?: return@mapNotNull null
                val lon = incidente.longitud ?: return@mapNotNull null
                val distancia = distanciaMetros(latitud, longitud, lat, lon)
                if (distancia > categoria.radioDuplicadoM) return@mapNotNull null
                PosibleDuplicado(incidente.id, incidente.codigo, distancia, incidente.apoyos, incidente.diasAbierto)
            }
            .sortedBy { it.distanciaM }
    }

    override suspend fun entidadQueAtiende(latitud: Double, longitud: Double, serviceCode: String): EntidadResumen? {
        delay(demoraMs)
        demo.exigirUsuario()
        return RuteoDemo.entidad(RuteoDemo.zona(latitud, longitud), serviceCode)
    }

    override suspend fun apoyar(clienteId: String, incidenteId: String, fotos: List<String>): ReporteCreado {
        delay(demoraMs)
        demo.exigirUsuario()
        val incidente = demo.incidentes.value.firstOrNull { it.id == incidenteId }
            ?: throw ErrorCivika.DatosInvalidos("Incidente no encontrado")
        if (incidenteId !in demo.apoyados.value) {
            if (incidente.estado.familia !in FAMILIAS_POR_ATENDER) {
                throw ErrorCivika.DatosInvalidos("Este incidente ya está cerrado y no admite apoyos")
            }
            if (incidenteId in demo.propios.value) throw ErrorCivika.DatosInvalidos("No puedes apoyar tu propio reporte")
            demo.apoyados.update { it + incidenteId }
            cambiarApoyos(incidenteId, +1)
        }
        val actual = demo.incidentes.value.first { it.id == incidenteId }
        return ReporteCreado(
            actual.id,
            actual.codigo,
            actual.estado,
            entidadDemo(actual.zona, actual.categoria, actual.estado)?.nombre,
        )
    }

    override suspend fun retirarApoyo(incidenteId: String) {
        delay(demoraMs)
        demo.exigirUsuario()
        if (incidenteId in demo.apoyados.value) {
            demo.apoyados.update { it - incidenteId }
            cambiarApoyos(incidenteId, -1)
        }
    }

    override suspend fun denunciar(incidenteId: String, motivo: String): Boolean {
        delay(demoraMs)
        demo.exigirUsuario()
        if (incidenteId in demo.propios.value) throw ErrorCivika.DatosInvalidos("No puedes denunciar tu propio reporte")
        return false
    }

    override suspend fun verificarResolucion(incidenteId: String, sigueResuelto: Boolean): Estado {
        delay(demoraMs)
        demo.exigirUsuario()
        val incidente = demo.incidentes.value.firstOrNull { it.id == incidenteId }
            ?: throw ErrorCivika.DatosInvalidos("Incidente no encontrado")
        if (incidente.estado != Estado.RESUELTO) throw ErrorCivika.DatosInvalidos("Solo se verifica un incidente resuelto")
        demo.verificaciones.update { it + (incidenteId to sigueResuelto) }
        return incidente.estado
    }

    private fun cambiarApoyos(incidenteId: String, cambio: Int) {
        demo.incidentes.update { lista ->
            lista.map { if (it.id == incidenteId) it.copy(apoyos = (it.apoyos + cambio).coerceAtLeast(0)) else it }
        }
    }
}

class FakeReporteRepository(
    private val demo: DatosDemo = DatosDemo(),
    private val demoraMs: Long = 0,
) : ReporteRepository {

    private val creados = mutableMapOf<String, ReporteCreado>()

    override suspend fun subirFoto(clienteId: String, indice: Int, jpeg: ByteArray): String {
        delay(demoraMs)
        val usuario = demo.exigirUsuario()
        val ruta = "${usuario.id}/$clienteId-$indice.jpg"
        demo.fotosSubidas.update { it + ruta }
        return ruta
    }

    override suspend fun crear(reporte: ReporteNuevo): ReporteCreado {
        delay(demoraMs)
        demo.exigirUsuario()
        // Idempotente por cliente_id, como la RPC.
        creados[reporte.clienteId]?.let { return it }
        val zona = RuteoDemo.zona(reporte.latitud, reporte.longitud) ?: throw ErrorCivika.FueraDeZona()
        if (reporte.fotos.isEmpty()) throw ErrorCivika.DatosInvalidos("El reporte necesita al menos una foto")
        val categoria = CategoriasPiloto.todas.firstOrNull { it.id == reporte.categoriaId }
            ?: throw ErrorCivika.DatosInvalidos("Categoría inexistente o inactiva")
        val numero = demo.siguienteCodigo++
        // Como crear_reporte: sin regla de ruteo o con ubicación simulada va a moderación.
        val entidad = RuteoDemo.entidad(zona, categoria.serviceCode).takeUnless { reporte.ubicacionSimulada }
        val estado = if (entidad == null) Estado.EN_REVISION else Estado.DERIVADO
        val incidente = Incidente(
            id = "demo-$numero",
            codigo = "CVK-" + numero.toString().padStart(6, '0'),
            titulo = reporte.descripcion.trim().replace(Regex("\\s+"), " ").take(80),
            categoria = categoria,
            estado = estado,
            apoyos = 0,
            diasAbierto = 0,
            zona = zona,
            latitud = reporte.latitud,
            longitud = reporte.longitud,
            creadoEn = demo.ahora(),
            entidadCorta = entidad?.nombreCorto,
        )
        demo.incidentes.update { listOf(incidente) + it }
        demo.propios.update { it + incidente.id }
        return ReporteCreado(incidente.id, incidente.codigo, estado, entidad?.nombre).also { creados[reporte.clienteId] = it }
    }
}

class FakeNotificacionRepository(
    private val demo: DatosDemo = DatosDemo(),
    private val demoraMs: Long = 0,
) : NotificacionRepository {

    override suspend fun listar(): List<Notificacion> {
        delay(demoraMs)
        demo.exigirUsuario()
        return demo.notificaciones.value.sortedByDescending { it.fecha }
    }

    override suspend fun marcarLeida(id: String) {
        demo.exigirUsuario()
        demo.notificaciones.update { lista -> lista.map { if (it.id == id) it.copy(leida = true) else it } }
    }

    override suspend fun marcarTodasLeidas() {
        demo.exigirUsuario()
        demo.notificaciones.update { lista -> lista.map { it.copy(leida = true) } }
    }

    override suspend fun registrarDispositivo(token: String) {
        demo.exigirUsuario()
        demo.dispositivos.update { it + token }
    }

    override suspend fun eliminarDispositivo(token: String) {
        demo.dispositivos.update { it - token }
    }

    /** Tokens registrados, para las pruebas. */
    fun dispositivos(): Set<String> = demo.dispositivos.value
}

/** Cola en memoria. No envía nada sola: las pruebas deciden cuándo cambia el estado de un envío. */
class FakeColaReportesRepository : ColaReportesRepository {

    private val envios = MutableStateFlow(listOf<ReportePendiente>())

    override fun observar(usuarioId: String): Flow<List<ReportePendiente>> =
        envios.map { lista -> lista.filter { it.usuarioId == usuarioId } }

    override fun observarUno(clienteId: String): Flow<ReportePendiente?> =
        envios.map { lista -> lista.firstOrNull { it.clienteId == clienteId } }

    override suspend fun encolar(reporte: ReportePendiente) {
        envios.update { lista -> lista.filterNot { it.clienteId == reporte.clienteId } + reporte }
    }

    override suspend fun reintentar(clienteId: String) {
        actualizar(clienteId) {
            if (it.estado == EstadoEnvio.PENDIENTE || it.estado == EstadoEnvio.ERROR) {
                it.copy(estado = EstadoEnvio.PENDIENTE, motivoError = null, detalleError = null)
            } else {
                it
            }
        }
    }

    override suspend fun descartar(clienteId: String) {
        envios.update { lista -> lista.filterNot { it.clienteId == clienteId } }
    }

    fun actualizar(clienteId: String, cambio: (ReportePendiente) -> ReportePendiente) {
        envios.update { lista -> lista.map { if (it.clienteId == clienteId) cambio(it) else it } }
    }

    fun todos(): List<ReportePendiente> = envios.value
}

/** Copia sin conexión en memoria, con el mismo contrato que la de Room. */
class FakeCacheIncidentes : CacheIncidentes {
    private var lista: ListaPublica? = null
    private var categorias: List<Categoria> = emptyList()

    override suspend fun guardarIncidentes(incidentes: List<Incidente>, guardadaEn: Instant) {
        lista = ListaPublica(incidentes, guardadaEn).takeIf { incidentes.isNotEmpty() }
    }

    override suspend fun leerIncidentes(): ListaPublica? = lista

    override suspend fun guardarCategorias(categorias: List<Categoria>) {
        this.categorias = categorias
    }

    override suspend fun leerCategorias(): List<Categoria> = categorias
}

class FakeGeocodificador(private val direccion: String? = "Av. Universitaria, Cercado de Lima") : Geocodificador {
    var consultas = 0
        private set

    override suspend fun direccionAproximada(latitud: Double, longitud: Double): String? {
        consultas++
        return direccion
    }
}
