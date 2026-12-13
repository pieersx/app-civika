package pe.civika.app.feature.incidente

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pe.civika.app.device.AlmacenFotos
import pe.civika.shared.data.AuthRepository
import pe.civika.shared.data.ColaReportesRepository
import pe.civika.shared.data.IncidenteRepository
import pe.civika.shared.domain.ErrorCivika
import pe.civika.shared.domain.EstadoEnvio
import pe.civika.shared.domain.Incidente
import pe.civika.shared.domain.ReportePendiente
import pe.civika.shared.domain.TipoEnvio
import pe.civika.shared.domain.Validaciones
import pe.civika.shared.domain.ZonaPiloto
import pe.civika.shared.domain.usuario
import pe.civika.shared.sinFallar

data class ApoyarConFotosUiState(
    /** El incidente que se apoya; `null` mientras carga (o si no se pudo leer: igual se puede apoyar). */
    val incidente: Incidente? = null,
    val fotos: List<String> = emptyList(),
    val procesandoFoto: Boolean = false,
    val errorFoto: Boolean = false,
    val enviando: Boolean = false,
    val error: ErrorCivika? = null,
    /** El apoyo quedó hecho (sin fotos) o en la cola (con fotos): la hoja se cierra. */
    val listo: Boolean = false,
    /** El apoyo [listo] salió con fotos, por la cola: puede tardar en verse si no hay señal. */
    val conFotos: Boolean = false,
) {
    val puedeAgregarFotos: Boolean get() = fotos.size < Validaciones.MAX_FOTOS && !procesandoFoto && !enviando
}

/**
 * La hoja «Apoyar» del detalle (RF-07, ADR-26: un solo «Apoyar», con foto opcional). Con fotos, el apoyo va por la cola como el de «¿Es el mismo?»
 * (`apoyar_incidente` con `p_fotos`, que las guarda en un reporte de tipo apoyo): sale aunque no haya señal. Sin fotos,
 * se apoya en el momento.
 */
class ApoyarConFotosViewModel(
    private val incidenteId: String,
    private val incidentes: IncidenteRepository,
    private val cola: ColaReportesRepository,
    private val auth: AuthRepository,
    private val fotos: AlmacenFotos,
    private val nuevoId: () -> String = { UUID.randomUUID().toString() },
) : ViewModel() {

    /** El mismo id identifica la carpeta de las fotos y el envío: así reintentar no duplica (las RPC son idempotentes). */
    private var clienteId = nuevoId()

    private var guardandoFotos: Job? = null

    private val _estado = MutableStateFlow(ApoyarConFotosUiState())
    val estado: StateFlow<ApoyarConFotosUiState> = _estado.asStateFlow()

    private val _requiereSesion = Channel<Unit>(Channel.CONFLATED)

    /** Una vez por intento sin sesión (o con la sesión vencida): la pantalla lleva a iniciar sesión, como el detalle. */
    val requiereSesion: Flow<Unit> = _requiereSesion.receiveAsFlow()

    init {
        viewModelScope.launch {
            val detalle = sinFallar { incidentes.detalle(incidenteId) }
            _estado.update { it.copy(incidente = detalle?.incidente) }
        }
    }

    fun agregarFoto(origen: String) = agregarFotos(listOf(origen))

    /**
     * Las fotos de la cámara o de la galería (varias a la vez), una tras otra en la misma corrutina: mientras se guarda
     * una, las demás esperan su turno en vez de perderse.
     */
    fun agregarFotos(origenes: List<String>) {
        val e = _estado.value
        if (!e.puedeAgregarFotos || e.listo) return
        val nuevas = origenes.take(Validaciones.MAX_FOTOS - e.fotos.size)
        if (nuevas.isEmpty()) return
        _estado.update { it.copy(procesandoFoto = true, errorFoto = false) }
        guardandoFotos = viewModelScope.launch {
            var fallo = false
            nuevas.forEach { origen ->
                val ruta = sinFallar { fotos.guardar(origen, clienteId) }
                if (ruta == null) {
                    fallo = true
                } else {
                    _estado.update { it.copy(fotos = (it.fotos + ruta).take(Validaciones.MAX_FOTOS)) }
                }
            }
            _estado.update { it.copy(procesandoFoto = false, errorFoto = fallo) }
        }
    }

    /** Mientras se envía (o ya se envió) las fotos no se tocan: el envío de la cola las lee de su ruta. */
    fun quitarFoto(ruta: String) {
        val e = _estado.value
        if (e.enviando || e.listo) return
        _estado.update { it.copy(fotos = it.fotos - ruta) }
        viewModelScope.launch { sinFallar { fotos.borrar(ruta) } }
    }

    /** «Apoyar y enviar fotos» o, si no hay fotos, «Apoyar sin fotos». */
    fun apoyar() {
        val e = _estado.value
        if (e.enviando || e.listo || e.procesandoFoto) return
        val usuario = auth.sesion.value.usuario
        if (usuario == null) {
            _requiereSesion.trySend(Unit)
            return
        }
        _estado.update { it.copy(enviando = true, error = null) }
        viewModelScope.launch {
            try {
                if (e.fotos.isEmpty()) {
                    incidentes.apoyar(clienteId, incidenteId)
                } else {
                    cola.encolar(pendiente(usuario.id, e))
                }
                _estado.update { it.copy(enviando = false, listo = true, conFotos = e.fotos.isNotEmpty()) }
            } catch (c: CancellationException) {
                throw c
            } catch (x: ErrorCivika.SesionRequerida) {
                _estado.update { it.copy(enviando = false) }
                _requiereSesion.trySend(Unit)
            } catch (x: ErrorCivika) {
                _estado.update { it.copy(enviando = false, error = x) }
            } catch (x: Exception) {
                _estado.update { it.copy(enviando = false, error = ErrorCivika.Desconocido(x)) }
            }
        }
    }

    /**
     * Tras un apoyo [ApoyarConFotosUiState.listo], la hoja puede volver a abrirse (por ejemplo, si retiró el apoyo):
     * empieza un envío nuevo, con otro id, y conserva el incidente ya cargado.
     */
    fun reiniciar() {
        val e = _estado.value
        if (!e.listo) return
        _estado.value = ApoyarConFotosUiState(incidente = e.incidente)
        // Uno sin fotos ya llegó y pudo retirarse: va otro id.
        if (!e.conFotos) {
            clienteId = nuevoId()
            return
        }
        // Un apoyo con fotos que sigue en la cola sin señal (el detalle aún no lo muestra) se reemplaza con el mismo id
        // en vez de sumar un segundo apoyo. Si ya se envió, el mismo id chocaría con el servidor: va otro.
        val anterior = clienteId
        viewModelScope.launch {
            val enCola = sinFallar { cola.observarUno(anterior).first() }
            if ((enCola == null || enCola.estado == EstadoEnvio.ENVIADO) && clienteId == anterior) clienteId = nuevoId()
        }
    }

    /** Al salir sin apoyar se borran las fotos guardadas; mientras se envía, no (la pantalla tampoco deja salir). */
    fun descartar() {
        val e = _estado.value
        if (e.enviando || e.listo) return
        // Una foto que se estaba guardando no debe volver al estado ni a la carpeta que se borra: la siguiente va a otra.
        guardandoFotos?.cancel()
        val carpeta = clienteId
        clienteId = nuevoId()
        _estado.update { it.copy(fotos = emptyList(), procesandoFoto = false, errorFoto = false) }
        viewModelScope.launch { sinFallar { fotos.borrarCarpeta(carpeta) } }
    }

    // El servidor ubica el apoyo en el incidente (`apoyar_incidente` usa su geometría): las coordenadas y la categoría
    // solo sirven para mostrar el envío en «Mis reportes». El título del incidente hace de descripción en esa tarjeta.
    private fun pendiente(usuarioId: String, e: ApoyarConFotosUiState): ReportePendiente {
        val incidente = e.incidente
        return ReportePendiente(
            clienteId = clienteId,
            usuarioId = usuarioId,
            tipo = TipoEnvio.APOYO,
            incidenteId = incidenteId,
            latitud = incidente?.latitud ?: ZonaPiloto.centro.latitud,
            longitud = incidente?.longitud ?: ZonaPiloto.centro.longitud,
            categoriaId = incidente?.categoria?.id ?: 0,
            categoriaNombre = incidente?.categoria?.nombre.orEmpty(),
            descripcion = incidente?.titulo.orEmpty(),
            fotos = e.fotos,
            creadoEnMs = System.currentTimeMillis(),
        )
    }
}
