package pe.civika.app.feature.reporte

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import pe.civika.app.FlagsApp
import pe.civika.app.device.AlmacenFotos
import pe.civika.app.device.ClasificadorImagen
import pe.civika.app.device.Conectividad
import pe.civika.app.device.UbicacionProvider
import pe.civika.shared.data.AuthRepository
import pe.civika.shared.data.ColaReportesRepository
import pe.civika.shared.data.IncidenteRepository
import pe.civika.shared.domain.Categoria
import pe.civika.shared.domain.Coordenada
import pe.civika.shared.domain.EntidadResumen
import pe.civika.shared.domain.ErrorCivika
import pe.civika.shared.domain.EstadoEnvio
import pe.civika.shared.domain.PosibleDuplicado
import pe.civika.shared.domain.ReportePendiente
import pe.civika.shared.domain.SugerenciaCategoria
import pe.civika.shared.domain.SugerenciaRegistrada
import pe.civika.shared.domain.TipoEnvio
import pe.civika.shared.domain.Validacion
import pe.civika.shared.domain.Validaciones
import pe.civika.shared.domain.ZonaPiloto
import pe.civika.shared.domain.sugerirCategoria
import pe.civika.shared.domain.usuario
import pe.civika.shared.sinFallar
import java.util.UUID

/** Los 3 pasos del reporte (ADR-26): foto y categoría, lugar y descripción, revisar y enviar. */
enum class PasoReporte { FOTO, LUGAR, REVISAR }

/** Quién atenderá el reporte, en el paso de revisar (ADR-26). */
sealed interface Atencion {
    data object Consultando : Atencion

    data class Entidad(val entidad: EntidadResumen) : Atencion

    /** Sin regla de ruteo, o con la ubicación simulada: moderación lo revisa antes de derivarlo. */
    data object Moderacion : Atencion

    /** No se pudo saber (sin señal o con un error): la pantalla no muestra la línea. */
    data object Desconocida : Atencion
}

/** A dónde va la pantalla cuando el envío termina. Se atiende una sola vez ([ReporteViewModel.salidaAtendida]). */
sealed interface SalidaReporte {
    /** Llegó al servidor: el detalle del incidente creado (o del apoyado), con su código y su entidad. */
    data class Detalle(val incidenteId: String, val codigo: String, val entidad: String?, val apoyo: Boolean) : SalidaReporte

    /** Quedó en la cola (sin señal, tarda o con error): «Mis reportes», donde se ve su estado. */
    data class MisReportes(val conError: Boolean) : SalidaReporte
}

data class ReporteUiState(
    val clienteId: String,
    val paso: PasoReporte = PasoReporte.FOTO,
    val fotos: List<String> = emptyList(),
    val procesandoFoto: Boolean = false,
    val errorFoto: Boolean = false,
    val latitud: Double? = null,
    val longitud: Double? = null,
    val ubicacionSimulada: Boolean = false,
    val buscandoUbicacion: Boolean = false,
    val ubicacionNoDisponible: Boolean = false,
    val categorias: List<Categoria> = emptyList(),
    val categoriaId: Int? = null,
    /** Lo que propone el clasificador del celular con la primera foto (ADR-13). Nunca elige la categoría por su cuenta. */
    val sugerencia: SugerenciaCategoria? = null,
    val descripcion: String = "",
    /** Se tocó «Continuar» en el paso del lugar: desde entonces se muestra el error de la descripción. */
    val intentoLugar: Boolean = false,
    val atencion: Atencion = Atencion.Desconocida,
    val duplicados: List<PosibleDuplicado> = emptyList(),
    val buscandoDuplicados: Boolean = false,
    /** Se está guardando en la cola o se espera a que salga: los botones esperan. */
    val enviando: Boolean = false,
    /** El reporte ya está en la cola: no se vuelve a enviar ni hay borrador que perder. */
    val encolado: Boolean = false,
    val error: ErrorCivika? = null,
    val salida: SalidaReporte? = null,
) {
    val fueraDeZona: Boolean
        get() = latitud != null && longitud != null && !ZonaPiloto.contiene(latitud, longitud)

    val ubicacionValida: Boolean get() = latitud != null && longitud != null && !fueraDeZona

    val validacionDescripcion: Validacion get() = Validaciones.descripcion(descripcion)

    val categoria: Categoria? get() = categorias.firstOrNull { it.id == categoriaId }

    /** La categoría de la [sugerencia], si ya se cargaron las categorías: es la que muestra el chip. */
    val categoriaSugerida: Categoria? get() = sugerencia?.let { s -> categorias.firstOrNull { it.serviceCode == s.serviceCode } }

    val puedeAgregarFotos: Boolean get() = fotos.size < Validaciones.MAX_FOTOS && !procesandoFoto

    val puedeContinuar: Boolean
        get() = when (paso) {
            PasoReporte.FOTO -> fotos.isNotEmpty() && !procesandoFoto && categoria != null
            PasoReporte.LUGAR -> ubicacionValida
            // Sin las categorías cargadas (p. ej. restaurado sin señal y sin copia) no hay con qué enviar.
            PasoReporte.REVISAR -> !enviando && !encolado && categoria != null
        }

    /** Pasos completados sobre 3, para la barra de progreso. */
    val progreso: Float get() = (paso.ordinal + 1) / PasoReporte.entries.size.toFloat()
}

/**
 * Estado del flujo de reporte. Lo que el ciudadano ya escribió sobrevive a la rotación y a que el sistema mate el
 * proceso: se guarda en [SavedStateHandle] y las fotos están en el almacenamiento interno.
 *
 * No hay pantalla de confirmación (ADR-26): al enviar se espera a que la cola lo mande y [ReporteUiState.salida] dice
 * a dónde ir (el detalle si llegó, «Mis reportes» si quedó guardado sin señal o con error).
 */
class ReporteViewModel(
    private val estadoGuardado: SavedStateHandle,
    private val incidentes: IncidenteRepository,
    private val cola: ColaReportesRepository,
    private val auth: AuthRepository,
    private val fotos: AlmacenFotos,
    private val ubicacion: UbicacionProvider,
    private val clasificador: ClasificadorImagen,
    /** Con la sugerencia de categoría apagada (ADR-13) no se clasifica la foto ni aparece el chip. */
    private val flags: FlagsApp,
    /** Sin señal no se espera al envío: queda en la cola y se va a «Mis reportes». */
    private val conectividad: Conectividad,
    private val nuevoId: () -> String = { UUID.randomUUID().toString() },
) : ViewModel() {

    private val _estado = MutableStateFlow(restaurar())
    val estado: StateFlow<ReporteUiState> = _estado.asStateFlow()

    private var esperandoEnvio: Job? = null
    private var buscandoDuplicados: Job? = null
    private var consultandoEntidad: Job? = null
    private var clasificando: Job? = null

    /** El widget pidió otro reporte mientras este se encolaba: se empieza al terminar. */
    private var nuevoAlEncolar = false

    init {
        viewModelScope.launch {
            sinFallar { incidentes.categorias() }?.let { categorias -> actualizar { it.copy(categorias = categorias) } }
            // Restaurado en el paso de revisar: lo que depende de la red se vuelve a pedir, ya con las categorías.
            val e = _estado.value
            if (e.paso == PasoReporte.REVISAR && !e.encolado) prepararRevision()
        }
        if (_estado.value.encolado) esperarResultado(_estado.value.clienteId)
        // Si el proceso murió antes de clasificar la primera foto (o esa foto ya no existe), se clasifica ahora.
        val primera = _estado.value.fotos.firstOrNull()
        if (primera != null && estadoGuardado.get<String>(SUGERENCIA_FOTO) != primera) sugerirCategoriaDe(primera)
    }

    // ---- Paso 1: fotos y categoría ----

    fun agregarFoto(origen: String) {
        if (!_estado.value.puedeAgregarFotos) return
        actualizar { it.copy(procesandoFoto = true, errorFoto = false) }
        viewModelScope.launch {
            val ruta = sinFallar { fotos.guardar(origen, _estado.value.clienteId) }
            val esLaPrimera = ruta != null && _estado.value.fotos.isEmpty()
            actualizar {
                if (ruta == null) {
                    it.copy(procesandoFoto = false, errorFoto = true)
                } else {
                    it.copy(procesandoFoto = false, fotos = (it.fotos + ruta).take(Validaciones.MAX_FOTOS))
                }
            }
            if (esLaPrimera && ruta != null) sugerirCategoriaDe(ruta)
        }
    }

    /** Clasifica en el celular la copia ya guardada (sin EXIF): la foto no sale del dispositivo. */
    private fun sugerirCategoriaDe(ruta: String) {
        if (!flags.sugerenciaCategoria) return
        clasificando?.cancel()
        clasificando = viewModelScope.launch {
            // Sin sugerencia el flujo sigue igual: el ciudadano elige como siempre.
            val sugerencia = sinFallar { sugerirCategoria(clasificador.etiquetar(ruta)) }
            // Si mientras tanto quitó esa foto, la sugerencia ya no le corresponde.
            if (_estado.value.fotos.firstOrNull() != ruta) return@launch
            estadoGuardado[SUGERENCIA_FOTO] = ruta
            actualizar { it.copy(sugerencia = sugerencia) }
        }
    }

    fun quitarFoto(ruta: String) {
        val eraLaPrimera = _estado.value.fotos.firstOrNull() == ruta
        actualizar { it.copy(fotos = it.fotos - ruta) }
        if (eraLaPrimera) {
            // La sugerencia es de la primera foto: si esa se va, se calcula con la que queda primera.
            clasificando?.cancel()
            actualizar { it.copy(sugerencia = null) }
            _estado.value.fotos.firstOrNull()?.let(::sugerirCategoriaDe)
        }
        viewModelScope.launch { fotos.borrar(ruta) }
    }

    fun cambiarCategoria(id: Int) = actualizar { it.copy(categoriaId = id) }

    /** El ciudadano tocó el chip: elige la categoría sugerida. Es la única forma de que la sugerencia se seleccione. */
    fun aceptarSugerencia() {
        val sugerida = _estado.value.categoriaSugerida ?: return
        cambiarCategoria(sugerida.id)
    }

    // ---- Paso 2: lugar y descripción ----

    fun ubicarme() {
        if (_estado.value.buscandoUbicacion) return
        actualizar { it.copy(buscandoUbicacion = true, ubicacionNoDisponible = false) }
        viewModelScope.launch {
            val obtenida = sinFallar { ubicacion.ubicacionActual() }
            actualizar {
                if (obtenida == null) {
                    it.copy(buscandoUbicacion = false, ubicacionNoDisponible = true)
                } else {
                    it.copy(
                        buscandoUbicacion = false,
                        latitud = obtenida.latitud,
                        longitud = obtenida.longitud,
                        // Una vez marcada como simulada sigue así aunque luego se ajuste el punto a mano.
                        ubicacionSimulada = it.ubicacionSimulada || obtenida.simulada,
                    )
                }
            }
        }
    }

    /** El ciudadano arrastró el mapa: el punto elegido es el centro. */
    fun moverPunto(latitud: Double, longitud: Double) {
        actualizar { it.copy(latitud = latitud, longitud = longitud) }
    }

    /** Centro inicial del mapa de ajuste: lo ya elegido o, si no hay nada, el centro de la zona piloto. */
    fun centroInicial(): Coordenada {
        val e = _estado.value
        return if (e.latitud != null && e.longitud != null) Coordenada(e.latitud, e.longitud) else ZonaPiloto.centro
    }

    fun cambiarDescripcion(texto: String) = actualizar { it.copy(descripcion = texto.take(Validaciones.DESCRIPCION_MAX + 1)) }

    // ---- Navegación entre pasos ----

    fun siguiente() {
        val e = _estado.value
        when (e.paso) {
            PasoReporte.FOTO -> if (e.puedeContinuar) irA(PasoReporte.LUGAR)
            PasoReporte.LUGAR -> when {
                !e.ubicacionValida -> Unit
                !e.validacionDescripcion.esValida -> actualizar { it.copy(intentoLugar = true) }
                else -> {
                    irA(PasoReporte.REVISAR)
                    prepararRevision()
                }
            }
            PasoReporte.REVISAR -> enviar()
        }
    }

    /**
     * Vuelve un paso sin perder lo escrito. `false` si no hay paso anterior y la pantalla debe cerrarse (también con el
     * reporte ya en la cola: sale solo).
     */
    fun atras(): Boolean {
        val e = _estado.value
        if (e.encolado) return false
        val anterior = when (e.paso) {
            PasoReporte.FOTO -> return false
            PasoReporte.LUGAR -> PasoReporte.FOTO
            PasoReporte.REVISAR -> PasoReporte.LUGAR
        }
        if (e.enviando) return true
        if (e.paso == PasoReporte.REVISAR) cancelarRevision()
        irA(anterior)
        return true
    }

    /**
     * El botón «Reportar» del widget con el reporte ya abierto (ADR-25): vuelve al paso de la foto sin perder lo escrito.
     * Si este reporte ya está en la cola, empieza uno nuevo (el enviado sigue en la cola); si se está encolando, lo
     * empieza en cuanto termine.
     */
    fun volverAlPasoFoto() {
        val e = _estado.value
        when {
            e.encolado -> empezarNuevo()
            e.enviando -> nuevoAlEncolar = true
            else -> {
                cancelarRevision()
                actualizar { it.copy(intentoLugar = false) }
                irA(PasoReporte.FOTO)
            }
        }
    }

    /** Deja el formulario en blanco para otro reporte; las categorías ya cargadas se conservan. */
    private fun empezarNuevo() {
        esperandoEnvio?.cancel()
        clasificando?.cancel()
        cancelarRevision()
        estadoGuardado.remove<String>(SUGERENCIA_FOTO)
        val clienteId = nuevoId()
        actualizar { ReporteUiState(clienteId = clienteId, categorias = it.categorias) }
    }

    /** ¿Hay algo escrito que se perdería al salir? */
    fun hayBorrador(): Boolean {
        val e = _estado.value
        return !e.encolado && (e.fotos.isNotEmpty() || e.descripcion.isNotBlank())
    }

    // ---- Paso 3: revisar y enviar ----

    /** Al llegar al paso 3: quién lo atenderá y si ya hay un reporte del mismo problema cerca, a la vez. */
    private fun prepararRevision() {
        buscarDuplicados()
        consultarEntidad()
    }

    private fun cancelarRevision() {
        buscandoDuplicados?.cancel()
        consultandoEntidad?.cancel()
        actualizar { it.copy(buscandoDuplicados = false, duplicados = emptyList(), atencion = Atencion.Desconocida) }
    }

    private fun buscarDuplicados() {
        val e = _estado.value
        val lat = e.latitud ?: return
        val lon = e.longitud ?: return
        val categoriaId = e.categoriaId ?: return
        actualizar { it.copy(buscandoDuplicados = true, duplicados = emptyList(), error = null) }
        buscandoDuplicados?.cancel()
        buscandoDuplicados = viewModelScope.launch {
            // Sin conexión también se puede reportar (RF-15): no se ofrece nada y el servidor decide.
            val encontrados = sinFallar { incidentes.buscarDuplicados(lat, lon, categoriaId) }.orEmpty()
            actualizar { it.copy(buscandoDuplicados = false, duplicados = encontrados) }
        }
    }

    private fun consultarEntidad() {
        val e = _estado.value
        val lat = e.latitud ?: return
        val lon = e.longitud ?: return
        val categoria = e.categoria ?: return
        consultandoEntidad?.cancel()
        // `entidad_que_atiende` no sabe de la ubicación simulada: esos reportes siempre pasan por moderación.
        if (e.ubicacionSimulada) {
            actualizar { it.copy(atencion = Atencion.Moderacion) }
            return
        }
        actualizar { it.copy(atencion = Atencion.Consultando) }
        consultandoEntidad = viewModelScope.launch {
            val atencion = sinFallar {
                incidentes.entidadQueAtiende(lat, lon, categoria.serviceCode)?.let(Atencion::Entidad) ?: Atencion.Moderacion
            } ?: Atencion.Desconocida
            actualizar { it.copy(atencion = atencion) }
        }
    }

    /** «Enviar reporte»: un incidente nuevo. */
    fun enviar() = encolar(TipoEnvio.NUEVO, incidenteId = null)

    /** «Apoyar ese»: el problema ya estaba reportado; las fotos se suman a ese incidente. */
    fun apoyar(duplicado: PosibleDuplicado) = encolar(TipoEnvio.APOYO, incidenteId = duplicado.incidenteId)

    private fun encolar(tipo: TipoEnvio, incidenteId: String?) {
        val e = _estado.value
        if (e.enviando || e.encolado || e.paso != PasoReporte.REVISAR) return
        val usuario = auth.sesion.value.usuario
        val lat = e.latitud
        val lon = e.longitud
        val categoria = e.categoria
        if (usuario == null) {
            actualizar { it.copy(error = ErrorCivika.SesionRequerida()) }
            return
        }
        if (lat == null || lon == null || categoria == null || e.fotos.isEmpty()) return
        // Se registra la sugerida, no la elegida, para medir el acierto (ADR-13), y solo completa (categoría y confianza).
        // Solo la mide crear_reporte: un apoyo no la lleva.
        val sugerida = e.categoriaSugerida.takeIf { tipo == TipoEnvio.NUEVO }
        actualizar { it.copy(enviando = true, error = null) }
        viewModelScope.launch {
            try {
                cola.encolar(
                    ReportePendiente(
                        clienteId = e.clienteId,
                        usuarioId = usuario.id,
                        tipo = tipo,
                        incidenteId = incidenteId,
                        latitud = lat,
                        longitud = lon,
                        categoriaId = categoria.id,
                        categoriaNombre = categoria.nombre,
                        descripcion = e.descripcion.trim(),
                        fotos = e.fotos,
                        ubicacionSimulada = e.ubicacionSimulada,
                        sugerencia = sugerida?.let { SugerenciaRegistrada.de(it.id, e.sugerencia?.confianza) },
                        creadoEnMs = System.currentTimeMillis(),
                    ),
                )
                actualizar { it.copy(encolado = true) }
                if (nuevoAlEncolar) {
                    nuevoAlEncolar = false
                    empezarNuevo()
                } else {
                    esperarResultado(e.clienteId)
                }
            } catch (c: CancellationException) {
                throw c
            } catch (x: Exception) {
                // No se encoló: el borrador sigue y el ciudadano ve el error donde estaba.
                nuevoAlEncolar = false
                actualizar { it.copy(enviando = false, error = ErrorCivika.Desconocido(x)) }
            }
        }
    }

    /**
     * Espera a que la cola mande el reporte, como mucho [ESPERA_ENVIO_MS]: si llega, al detalle; si no hay señal, el
     * intento falla o tarda demasiado, a «Mis reportes» (la cola lo sigue intentando sola).
     */
    private fun esperarResultado(clienteId: String) {
        esperandoEnvio?.cancel()
        actualizar { it.copy(enviando = true) }
        esperandoEnvio = viewModelScope.launch {
            val salida = withTimeoutOrNull(ESPERA_ENVIO_MS) {
                combine(cola.observarUno(clienteId), conectividad.conectada, ::salidaDe).filterNotNull().first()
            } ?: SalidaReporte.MisReportes(conError = false)
            actualizar { it.copy(enviando = false, salida = salida) }
        }
    }

    private fun salidaDe(envio: ReportePendiente?, conectada: Boolean): SalidaReporte? {
        val creado = envio?.incidenteCreadoId
        return when {
            envio == null -> null
            envio.estado == EstadoEnvio.ENVIADO && creado != null ->
                SalidaReporte.Detalle(creado, envio.codigo.orEmpty(), envio.entidad, apoyo = envio.tipo == TipoEnvio.APOYO)
            envio.estado == EstadoEnvio.ERROR -> SalidaReporte.MisReportes(conError = true)
            // Un intento ya falló (sin conexión, sesión vencida): sigue en la cola y se reintenta solo.
            envio.estado == EstadoEnvio.PENDIENTE && envio.motivoError != null -> SalidaReporte.MisReportes(conError = false)
            !conectada -> SalidaReporte.MisReportes(conError = false)
            else -> null
        }
    }

    /** La pantalla ya navegó con la [ReporteUiState.salida]. */
    fun salidaAtendida() = actualizar { it.copy(salida = null) }

    /** El ciudadano salió sin enviar: se borran las fotos que ya estaban guardadas. */
    fun descartarBorrador() {
        val e = _estado.value
        if (e.encolado) return
        viewModelScope.launch { fotos.borrarCarpeta(e.clienteId) }
    }

    fun errorMostrado() = actualizar { it.copy(error = null) }

    // ---- Estado guardado ----

    private fun irA(paso: PasoReporte) = actualizar { it.copy(paso = paso, error = null) }

    private fun actualizar(cambio: (ReporteUiState) -> ReporteUiState) {
        _estado.update(cambio)
        guardar(_estado.value)
    }

    private fun guardar(e: ReporteUiState) {
        estadoGuardado[PASO] = e.paso.name
        estadoGuardado[ENCOLADO] = e.encolado
        estadoGuardado[FOTOS] = ArrayList(e.fotos)
        estadoGuardado[LATITUD] = e.latitud
        estadoGuardado[LONGITUD] = e.longitud
        estadoGuardado[SIMULADA] = e.ubicacionSimulada
        estadoGuardado[CATEGORIA] = e.categoriaId
        estadoGuardado[SUGERENCIA_CODIGO] = e.sugerencia?.serviceCode
        estadoGuardado[SUGERENCIA_CONFIANZA] = e.sugerencia?.confianza
        estadoGuardado[DESCRIPCION] = e.descripcion
        estadoGuardado[CLIENTE_ID] = e.clienteId
    }

    private fun restaurar(): ReporteUiState {
        val clienteId = estadoGuardado.get<String>(CLIENTE_ID) ?: nuevoId()
        val nombrePaso = estadoGuardado.get<String>(PASO)
        // Un borrador de la versión de 5 pasos guardaba «ENVIADO» en vez de la marca de encolado.
        val encolado = estadoGuardado.get<Boolean>(ENCOLADO) ?: (nombrePaso == "ENVIADO")
        val rutas = estadoGuardado.get<ArrayList<String>>(FOTOS).orEmpty().filter(fotos::existe)
        val categoriaId = estadoGuardado.get<Int>(CATEGORIA)
        val latitud = estadoGuardado.get<Double>(LATITUD)
        val longitud = estadoGuardado.get<Double>(LONGITUD)
        val paso = when {
            encolado -> PasoReporte.REVISAR
            else -> pasoRestaurado(nombrePaso, completo = rutas.isNotEmpty() && categoriaId != null, conLugar = latitud != null && longitud != null)
        }
        return ReporteUiState(
            clienteId = clienteId,
            paso = paso,
            fotos = rutas,
            latitud = latitud,
            longitud = longitud,
            ubicacionSimulada = estadoGuardado.get<Boolean>(SIMULADA) ?: false,
            categoriaId = categoriaId,
            sugerencia = restaurarSugerencia(rutas),
            descripcion = estadoGuardado.get<String>(DESCRIPCION).orEmpty(),
            encolado = encolado,
            enviando = encolado,
        )
    }

    /**
     * El paso guardado, también con los nombres de la versión de 5 pasos (FOTO, UBICACION, CATEGORIA, DUPLICADOS). Si
     * le falta lo de un paso anterior (la foto ya no existe, por ejemplo), se vuelve al primero.
     */
    private fun pasoRestaurado(nombre: String?, completo: Boolean, conLugar: Boolean): PasoReporte {
        val guardado = when (nombre) {
            "LUGAR", "UBICACION", "CATEGORIA" -> PasoReporte.LUGAR
            "REVISAR", "DUPLICADOS" -> PasoReporte.REVISAR
            else -> PasoReporte.FOTO
        }
        return when {
            guardado == PasoReporte.FOTO || !completo -> PasoReporte.FOTO
            guardado == PasoReporte.REVISAR && !conLugar -> PasoReporte.LUGAR
            else -> guardado
        }
    }

    /** Solo si es de la foto que hoy va primera; si no, el `init` la vuelve a calcular. */
    private fun restaurarSugerencia(rutas: List<String>): SugerenciaCategoria? {
        if (!flags.sugerenciaCategoria || rutas.isEmpty() || estadoGuardado.get<String>(SUGERENCIA_FOTO) != rutas.first()) return null
        val codigo = estadoGuardado.get<String>(SUGERENCIA_CODIGO) ?: return null
        val confianza = estadoGuardado.get<Float>(SUGERENCIA_CONFIANZA) ?: return null
        return SugerenciaCategoria(codigo, confianza)
    }

    companion object {
        /** Lo que se espera al envío antes de mandar al ciudadano a «Mis reportes» con el reporte en la cola. */
        const val ESPERA_ENVIO_MS = 15_000L

        private const val PASO = "paso"
        private const val ENCOLADO = "encolado"
        private const val FOTOS = "fotos"
        private const val LATITUD = "latitud"
        private const val LONGITUD = "longitud"
        private const val SIMULADA = "simulada"
        private const val CATEGORIA = "categoria"
        private const val DESCRIPCION = "descripcion"
        private const val CLIENTE_ID = "cliente_id"
        private const val SUGERENCIA_CODIGO = "sugerencia_codigo"
        private const val SUGERENCIA_CONFIANZA = "sugerencia_confianza"

        /** La foto con la que se calculó la sugerencia (aunque no haya salido ninguna). */
        private const val SUGERENCIA_FOTO = "sugerencia_foto"
    }
}
