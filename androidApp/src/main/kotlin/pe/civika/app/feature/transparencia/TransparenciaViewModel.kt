package pe.civika.app.feature.transparencia

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pe.civika.shared.data.IncidenteRepository
import pe.civika.shared.domain.ErrorCivika
import pe.civika.shared.domain.IndicadorPublico

sealed interface TransparenciaUiState {
    data object Cargando : TransparenciaUiState

    /** Una falla de red nunca se muestra como «cero incidentes». */
    data class Error(val error: ErrorCivika) : TransparenciaUiState

    data object Vacio : TransparenciaUiState

    /** Se ven las cifras de una Zona a la vez: la [elegida] en el selector (chips). */
    data class Listo(val zonas: List<IndicadorPublico>, val elegida: IndicadorPublico) : TransparenciaUiState
}

/** Indicadores públicos por Zona (RF-14). No necesita sesión. */
class TransparenciaViewModel(private val incidentes: IncidenteRepository) : ViewModel() {

    private val _estado = MutableStateFlow<TransparenciaUiState>(TransparenciaUiState.Cargando)
    val estado: StateFlow<TransparenciaUiState> = _estado.asStateFlow()

    /** Solo vale la última carga: una anterior más lenta no pisa su resultado. */
    private var carga: Job? = null

    /** Se conserva al reintentar, si la Zona sigue en la lista. */
    private var zonaElegida: String? = null

    init {
        reintentar()
    }

    fun elegirZona(zona: String) {
        zonaElegida = zona
        _estado.update { e ->
            if (e is TransparenciaUiState.Listo) e.zonas.firstOrNull { it.zona == zona }?.let { e.copy(elegida = it) } ?: e else e
        }
    }

    fun reintentar() {
        carga?.cancel()
        _estado.value = TransparenciaUiState.Cargando
        carga = viewModelScope.launch {
            _estado.value = try {
                val zonas = incidentes.indicadoresPublicos()
                if (zonas.isEmpty()) {
                    TransparenciaUiState.Vacio
                } else {
                    TransparenciaUiState.Listo(zonas, zonas.firstOrNull { it.zona == zonaElegida } ?: zonas.first())
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ErrorCivika) {
                TransparenciaUiState.Error(e)
            } catch (e: Exception) {
                TransparenciaUiState.Error(ErrorCivika.Desconocido(e))
            }
        }
    }
}
