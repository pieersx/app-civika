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
) : ViewModel() {

    private val _estado = MutableStateFlow(MapaUiState())
    val estado: StateFlow<MapaUiState> = _estado.asStateFlow()

    // Antes del `init`: si se declarara después, su `= null` borraría la carga que el `init` acaba de lanzar.
    private var carga: Job? = null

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
    }

    fun cargar() {
        _estado.update { it.copy(cargando = true, error = null) }
        // Tocar «Reintentar» varias veces no deja cargas en paralelo: una respuesta vieja no pisa a la nueva.
        carga?.cancel()
        carga = viewModelScope.launch {
            try {
                // Las categorías vienen con la lista (de la red o, sin señal, las guardadas): sin ellas el mapa se ve
                // igual, sin los chips de categoría.
                val lista = incidentes.listarConOrigen()
                _estado.update {
                    it.copy(cargando = false, todos = lista.incidentes, categorias = lista.categorias, guardadaEn = lista.guardadaEn)
                }
                // El mapa ya se ve; las miniaturas de la vista en lista llegan después, firmadas en un solo lote.
                val urls = incidentes.urlsDePortadasDe(lista.incidentes)
                if (urls.isNotEmpty()) _estado.update { it.copy(portadas = it.portadas + urls) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ErrorCivika) {
                _estado.update { it.copy(cargando = false, error = e) }
            } catch (e: Exception) {
                _estado.update { it.copy(cargando = false, error = ErrorCivika.Desconocido(e)) }
            }
        }
    }

    fun alternarCategoria(serviceCode: String) = _estado.update { it.copy(filtro = it.filtro.conCategoria(serviceCode)) }

    fun alternarFamilia(familia: Familia) = _estado.update { it.copy(filtro = it.filtro.conFamilia(familia)) }

    fun limpiarFiltros() = _estado.update { it.copy(filtro = FiltroMapa()) }

    fun seleccionar(incidenteId: String?) = _estado.update { it.copy(seleccionadoId = incidenteId) }

    fun alternarLista() = _estado.update { it.copy(verComoLista = !it.verComoLista) }
}
