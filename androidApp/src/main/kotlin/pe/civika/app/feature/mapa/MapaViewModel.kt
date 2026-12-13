package pe.civika.app.feature.mapa

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pe.civika.app.device.Conectividad
import pe.civika.app.device.alVolverLaRed
import pe.civika.shared.data.CambiosIncidentes
import pe.civika.shared.data.IncidenteRepository
import pe.civika.shared.data.urlsDePortadasDe
import pe.civika.shared.domain.Categoria
import pe.civika.shared.domain.ErrorCivika
import pe.civika.shared.domain.FiltroMapa
import pe.civika.shared.domain.Familia
import pe.civika.shared.domain.Incidente
import pe.civika.shared.domain.filtrar
import kotlin.time.Instant

data class MapaUiState(
    val cargando: Boolean = true,
    val error: ErrorCivika? = null,
    val todos: List<Incidente> = emptyList(),
    val categorias: List<Categoria> = emptyList(),
    val filtro: FiltroMapa = FiltroMapa(),
    val seleccionadoId: String? = null,
    /** Alternativa accesible al mapa: los mismos incidentes como lista. */
    val verComoLista: Boolean = false,
    /** Sin señal: los incidentes son la última copia guardada, de esta fecha (RNF-11). `null` si llegaron de la red. */
    val guardadaEn: Instant? = null,
    /** URL firmadas de las miniaturas de la lista, por ruta: llegan después de los incidentes (ver `urlDe`). */
    val portadas: Map<String, String> = emptyMap(),
) {
    val visibles: List<Incidente> get() = filtrar(todos, filtro)
    val seleccionado: Incidente? get() = visibles.firstOrNull { it.id == seleccionadoId }
}

class MapaViewModel(
    private val incidentes: IncidenteRepository,
    private val conectividad: Conectividad,
    private val cambios: CambiosIncidentes,
) : ViewModel() {

    private val _estado = MutableStateFlow(MapaUiState())
    val estado: StateFlow<MapaUiState> = _estado.asStateFlow()

    // Antes del `init`: si se declarara después, su `= null` borraría la carga que el `init` acaba de lanzar.
    private var carga: Job? = null

    /** Si la carga en curso la pidió el ciudadano («Reintentar»): su error se muestra aunque haya lista. */
    private var cargaVisible = false

    init {
        cargar()
        // Al volver la señal, si no se ve ya la lista de la red (se ve la copia, un error o una carga que empezó sin
        // señal), se recarga y la lista nueva reemplaza entera a la copia sin tocar «Reintentar».
        viewModelScope.launch {
            conectividad.alVolverLaRed().collect {
                val e = _estado.value
                if (e.cargando || e.error != null || e.guardadaEn != null) cargar()
            }
        }
        // Un reporte o un apoyo de este celular llegó al servidor: la lista se actualiza aunque el mapa no se vea.
        viewModelScope.launch { cambios.cambios.collect { recargar() } }
    }

    /**
     * La pestaña vuelve a verse (desde otra pestaña, el detalle o con la app en segundo plano): la lista se pide de
     * nuevo, salvo que ya haya una carga en curso (la del arranque, por ejemplo).
     */
    fun alVolverALaPantalla() {
        if (carga?.isActive != true) recargar()
    }

    /**
     * Pide la lista otra vez sin esqueleto ni aviso de error: el mapa, la posición, los filtros y la selección siguen
     * como estaban hasta que llega la lista nueva. Si falla y ya había algo que mostrar, se queda lo que se veía.
     */
    fun recargar() = lanzarCarga(pedidaEnSilencio = true)

    fun cargar() = lanzarCarga(pedidaEnSilencio = false)

    private fun lanzarCarga(pedidaEnSilencio: Boolean) {
        // Una recarga silenciosa que reemplaza a un «Reintentar» en curso no lo vuelve silencioso: su error se ve.
        val silenciosa = pedidaEnSilencio && !(carga?.isActive == true && cargaVisible)
        cargaVisible = !silenciosa
        if (!silenciosa) _estado.update { it.copy(cargando = true, error = null) }
        // Tocar «Reintentar» varias veces no deja cargas en paralelo: una respuesta vieja no pisa a la nueva.
        carga?.cancel()
        carga = viewModelScope.launch {
            try {
                // Las categorías vienen con la lista (de la red o, sin señal, las guardadas): sin ellas el mapa se ve
                // igual, sin los chips de categoría.
                val lista = incidentes.listarConOrigen()
                _estado.update {
                    it.copy(
                        cargando = false,
                        error = null,
                        todos = lista.incidentes,
                        categorias = lista.categorias,
                        guardadaEn = lista.guardadaEn,
                    )
                }
                // El mapa ya se ve; las miniaturas de la vista en lista llegan después, firmadas en un solo lote.
                val urls = incidentes.urlsDePortadasDe(lista.incidentes)
                if (urls.isNotEmpty()) _estado.update { it.copy(portadas = it.portadas + urls) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ErrorCivika) {
                fallo(e, silenciosa)
            } catch (e: Exception) {
                fallo(ErrorCivika.Desconocido(e), silenciosa)
            }
        }
    }

    private fun fallo(error: ErrorCivika, silenciosa: Boolean) = _estado.update {
        if (silenciosa && it.todos.isNotEmpty()) it.copy(cargando = false) else it.copy(cargando = false, error = error)
    }

    fun alternarCategoria(serviceCode: String) = _estado.update { it.copy(filtro = it.filtro.conCategoria(serviceCode)) }

    fun alternarFamilia(familia: Familia) = _estado.update { it.copy(filtro = it.filtro.conFamilia(familia)) }

    fun limpiarFiltros() = _estado.update { it.copy(filtro = FiltroMapa()) }

    fun seleccionar(incidenteId: String?) = _estado.update { it.copy(seleccionadoId = incidenteId) }

    fun alternarLista() = _estado.update { it.copy(verComoLista = !it.verComoLista) }
}
