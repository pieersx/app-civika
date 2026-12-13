package pe.civika.shared.data

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import pe.civika.shared.domain.Estado
import pe.civika.shared.domain.ReporteCreado
import pe.civika.shared.domain.ReporteNuevo

/**
 * Avisa a las pantallas que muestran incidentes (Inicio, Mapa, Mis reportes) que un reporte o un apoyo hecho desde
 * este celular llegó al servidor, para que recarguen su lista sin que el ciudadano tenga que refrescarla.
 */
interface CambiosIncidentes {
    val cambios: Flow<Unit>

    fun avisar()
}

/**
 * Vive lo que la app. Un aviso sin nadie escuchando se pierde: no hace falta guardarlo, porque cada pantalla también
 * recarga al volver a verse.
 */
class CambiosIncidentesEnMemoria : CambiosIncidentes {
    private val flujo = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    override val cambios: Flow<Unit> = flujo.asSharedFlow()

    override fun avisar() {
        flujo.tryEmit(Unit)
    }
}

/** Un reporte creado (desde la cola, ADR-6) cambia la lista pública: se avisa. Si el envío falla, no. */
class ReportesQueAvisan(
    private val real: ReporteRepository,
    private val cambios: CambiosIncidentes,
) : ReporteRepository by real {
    override suspend fun crear(reporte: ReporteNuevo): ReporteCreado = real.crear(reporte).also { cambios.avisar() }
}

/**
 * Lo que el ciudadano hace sobre un incidente cambia la lista pública: un apoyo (directo o desde la cola) o retirarlo
 * mueven el contador, una denuncia puede ocultarlo y «¿Sigue arreglado?» puede reabrirlo. Se avisa; si falla, no.
 */
class IncidentesQueAvisan(
    private val real: IncidenteRepository,
    private val cambios: CambiosIncidentes,
) : IncidenteRepository by real {
    override suspend fun apoyar(clienteId: String, incidenteId: String, fotos: List<String>): ReporteCreado =
        real.apoyar(clienteId, incidenteId, fotos).also { cambios.avisar() }

    override suspend fun retirarApoyo(incidenteId: String) = real.retirarApoyo(incidenteId).also { cambios.avisar() }

    override suspend fun denunciar(incidenteId: String, motivo: String): Boolean =
        real.denunciar(incidenteId, motivo).also { cambios.avisar() }

    override suspend fun verificarResolucion(incidenteId: String, sigueResuelto: Boolean): Estado =
        real.verificarResolucion(incidenteId, sigueResuelto).also { cambios.avisar() }
}
