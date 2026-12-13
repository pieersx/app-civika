package pe.civika.app.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pe.civika.app.device.Conectividad
import pe.civika.app.device.UbicacionProvider
import pe.civika.app.device.alVolverLaRed
import pe.civika.shared.data.AuthRepository
import pe.civika.shared.data.CambiosIncidentes
import pe.civika.shared.data.IncidenteRepository
import pe.civika.shared.data.NotificacionRepository
import pe.civika.shared.data.urlsDePortadasDe
import pe.civika.shared.domain.Categoria
import pe.civika.shared.domain.Coordenada
import pe.civika.shared.domain.ErrorCivika
import pe.civika.shared.domain.EstadoSesion
import pe.civika.shared.domain.Incidente
import pe.civika.shared.domain.IncidenteCercano
import pe.civika.shared.domain.ZonaPiloto
import pe.civika.shared.domain.cercaDeTi
import pe.civika.shared.domain.reporteEnCurso
import pe.civika.shared.domain.usuario
import pe.civika.shared.sinFallar
import kotlin.time.Instant

sealed interface HomeUiState {
    data object Cargando : HomeUiState

    data class Error(val error: ErrorCivika) : HomeUiState

    /** Tablero `Inicio` del lienzo: «Tu reporte en curso» y «Cerca de ti» con filtro por categoría. */
    data class Listo(
        /** `null` si no hay sesión: el saludo es genérico. */
        val nombre: String?,
        /** El reporte propio más reciente que sigue abierto; `null` sin sesión o si no hay ninguno. */
        val enCurso: Incidente?,
        /** La lista pública entera; «Cerca de ti» sale de aquí. */
        val incidentes: List<Incidente>,
        /** Las categorías de los chips («Todos» va aparte). */
        val categorias: List<Categoria>,
        /** Desde dónde se mide «Cerca de ti»: el GPS si ya hay permiso, si no el centro de la zona piloto. */
        val desde: Coordenada,
        /** Id de la categoría elegida; `null` es «Todos». */
        val filtro: Int? = null,
        val noLeidas: Int,
        val refrescando: Boolean = false,
        /** Sin señal: la lista es la última copia guardada, de esta fecha (RNF-11). `null` si llegó de la red. */
        val guardadaEn: Instant? = null,
        /** URL firmadas de las miniaturas, por ruta: llegan después de la lista (ver `urlDe`). */
        val portadas: Map<String, String> = emptyMap(),
    ) : HomeUiState {
        val cercanos: List<IncidenteCercano> get() = cercaDeTi(incidentes, desde, filtro).take(MAX_CERCANOS)

        /** La Zona del incidente más próximo: dice dónde está «Cerca de ti» (la app no tiene los polígonos). */
        val zona: String? get() = cercaDeTi(incidentes, desde).firstOrNull()?.incidente?.zona
    }
}

/** «Cerca de ti» muestra pocos: el resto está en «Ver en el mapa». */
private const val MAX_CERCANOS = 5

class HomeViewModel(
    private val incidentes: IncidenteRepository,
    private val notificaciones: NotificacionRepository,
    private val auth: AuthRepository,
    private val conectividad: Conectividad,
    private val ubicacion: UbicacionProvider,
    private val cambios: CambiosIncidentes,
) : ViewModel() {

    private val _estado = MutableStateFlow<HomeUiState>(HomeUiState.Cargando)
    val estado: StateFlow<HomeUiState> = _estado.asStateFlow()

    /** La carga en curso: una nueva la cancela, para que una respuesta vieja (p. ej. la copia) no pise a la nueva. */
    private var carga: Job? = null

    /** La firma de miniaturas en curso. */
    private var firma: Job? = null

    /** Se conserva entre recargas. */
    private var filtro: Int? = null

    /** Hasta que el GPS responda (o si no hay permiso: Inicio no lo pide), se mide desde el centro de la zona piloto. */
    private var desde: Coordenada = ZonaPiloto.centro

    init {
        // Se vuelve a cargar al entrar o salir de una cuenta: cambian el saludo, el contador y «Tu reporte en curso».
        viewModelScope.launch {
            auth.sesion
                .filter { it !is EstadoSesion.Cargando }
                .map { it.usuario?.id }
                .distinctUntilChanged()
                .collect { lanzarCarga(mostrarEsqueleto = true) }
        }
        // Al volver la señal, si no se ve ya la lista de la red (se ve la copia, un error o una carga que empezó sin
        // señal), se recarga y la lista nueva reemplaza entera a la copia sin tocar «Reintentar».
        viewModelScope.launch {
            conectividad.alVolverLaRed().collect {
                val e = _estado.value
                if (e !is HomeUiState.Listo || e.guardadaEn != null || e.refrescando) refrescar()
            }
        }
        // Un reporte o un apoyo de este celular llegó al servidor: «Cerca de ti» y «Tu reporte en curso» se actualizan.
        viewModelScope.launch { cambios.cambios.collect { recargar() } }
        // El GPS puede tardar: la lista no lo espera, se reordena cuando llega.
        viewModelScope.launch {
            sinFallar { ubicacion.ubicacionActual() }?.let { obtenida ->
                desde = Coordenada(obtenida.latitud, obtenida.longitud)
                _estado.update { if (it is HomeUiState.Listo) it.copy(desde = desde) else it }
            }
        }
    }

    fun elegirCategoria(categoriaId: Int?) {
        filtro = categoriaId
        _estado.update { if (it is HomeUiState.Listo) it.copy(filtro = categoriaId) else it }
    }

    fun refrescar() {
        _estado.update { if (it is HomeUiState.Listo) it.copy(refrescando = true) else it }
        lanzarCarga(mostrarEsqueleto = _estado.value !is HomeUiState.Listo)
    }

    /**
     * Inicio vuelve a verse (desde otra pestaña, el detalle o con la app en segundo plano): se pide de nuevo, salvo
     * que ya haya una carga en curso (la del arranque, por ejemplo).
     */
    fun alVolverALaPantalla() {
        if (carga?.isActive != true) recargar()
    }

    /**
     * Pide todo otra vez sin esqueleto ni indicador: lo que se ve se queda hasta que llega lo nuevo y, si falla, se
     * queda lo que se veía. Si aún no había nada (un error), se muestra el esqueleto como al reintentar.
     */
    fun recargar() {
        val actual = _estado.value
        // Si reemplaza a un refresco que pidió el ciudadano, su falla se muestra como la del refresco.
        val refrescoEnCurso = actual is HomeUiState.Listo && actual.refrescando
        lanzarCarga(mostrarEsqueleto = actual !is HomeUiState.Listo, conservarSiFalla = !refrescoEnCurso)
    }

    private fun lanzarCarga(mostrarEsqueleto: Boolean, conservarSiFalla: Boolean = false) {
        carga?.cancel()
        carga = viewModelScope.launch { cargar(mostrarEsqueleto, conservarSiFalla) }
    }

    /** Aparte de la carga: un refresco no la deja a medias ni la carga espera a la red de Storage. */
    private fun firmarPortadas(lista: List<Incidente>) {
        firma?.cancel()
        firma = viewModelScope.launch {
            val urls = incidentes.urlsDePortadasDe(lista)
            if (urls.isNotEmpty()) _estado.update { if (it is HomeUiState.Listo) it.copy(portadas = it.portadas + urls) else it }
        }
    }

    private suspend fun cargar(mostrarEsqueleto: Boolean, conservarSiFalla: Boolean) {
        if (mostrarEsqueleto) _estado.value = HomeUiState.Cargando
        val usuario = auth.sesion.value.usuario
        try {
            coroutineScope {
                val lista = async { incidentes.listarConOrigen() }
                // «Tu reporte en curso» y el contador son un extra: si fallan, la pantalla se muestra igual.
                val enCurso = async { if (usuario == null) null else sinFallar { reporteEnCurso(incidentes.misIncidentes()) } }
                val noLeidas = async {
                    if (usuario == null) 0 else sinFallar { notificaciones.listar().count { !it.leida } } ?: 0
                }
                val publica = lista.await()
                // Las miniaturas que ya se veían se conservan al refrescar: no parpadean mientras se firman las nuevas.
                val portadas = (_estado.value as? HomeUiState.Listo)?.portadas.orEmpty()
                _estado.value = HomeUiState.Listo(
                    nombre = usuario?.nombre,
                    enCurso = enCurso.await(),
                    incidentes = publica.incidentes,
                    categorias = publica.categorias.filter { it.activa }
                        .ifEmpty { publica.incidentes.map { it.categoria }.distinct() }
                        .sortedBy { it.id },
                    desde = desde,
                    filtro = filtro,
                    noLeidas = noLeidas.await(),
                    guardadaEn = publica.guardadaEn,
                    portadas = portadas,
                )
                // La lista ya se ve; las miniaturas llegan después, firmadas en un solo lote.
                firmarPortadas(publica.incidentes)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ErrorCivika) {
            fallo(e, conservarSiFalla)
        } catch (e: Exception) {
            fallo(ErrorCivika.Desconocido(e), conservarSiFalla)
        }
    }

    private fun fallo(error: ErrorCivika, conservarSiFalla: Boolean) {
        _estado.update {
            if (conservarSiFalla && it is HomeUiState.Listo) it.copy(refrescando = false) else HomeUiState.Error(error)
        }
    }
}
