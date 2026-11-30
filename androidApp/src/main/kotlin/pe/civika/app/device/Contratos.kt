package pe.civika.app.device

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import pe.civika.app.ui.theme.ModoTema
import pe.civika.shared.domain.EtiquetaImagen

// Lo que los ViewModels necesitan del dispositivo, como interfaces: así se prueban sin Android.

/** Guarda las fotos de un reporte ya recomprimidas (JPEG ≤ 2 MB, sin EXIF) en el almacenamiento interno. */
interface AlmacenFotos {
    /** Re-codifica la imagen de [origen] (un `content://` o `file://`) y devuelve la ruta del JPEG, o `null` si falla. */
    suspend fun guardar(origen: String, clienteId: String): String?

    fun existe(ruta: String): Boolean

    suspend fun borrar(ruta: String)

    /** Borra todas las fotos del reporte. */
    suspend fun borrarCarpeta(clienteId: String)

    suspend fun leer(ruta: String): ByteArray?
}

/**
 * Reconoce qué hay en una foto con un modelo que corre en el celular, sin red (ADR-13). La foto nunca sale del
 * dispositivo: la sugerencia de categoría se arma con estas etiquetas en `shared` ([pe.civika.shared.domain.sugerirCategoria]).
 */
interface ClasificadorImagen {
    /** Etiquetas de la foto ya guardada en [ruta], con su confianza (0 a 1). */
    suspend fun etiquetar(ruta: String): List<EtiquetaImagen>
}

/** Si el celular tiene red (ADR-24). */
interface Conectividad {
    /** Emite el valor actual al suscribirse y después cada cambio. */
    val conectada: Flow<Boolean>
}

/** Una vez cada vez que la red vuelve tras perderse; nunca al suscribirse. */
fun Conectividad.alVolverLaRed(): Flow<Unit> = conectada.distinctUntilChanged().drop(1).filter { it }.map { }

data class UbicacionObtenida(val latitud: Double, val longitud: Double, val simulada: Boolean)

interface UbicacionProvider {
    /** La posición actual, o `null` si no hay permiso, GPS apagado o no se consiguió a tiempo. */
    suspend fun ubicacionActual(): UbicacionObtenida?
}

/** Token de FCM del dispositivo. Siempre `null` si Firebase no está configurado: nunca lanza. */
interface TokenDispositivo {
    suspend fun actual(): String?
}

/** Preferencias del usuario guardadas en el celular (DataStore). */
interface AjustesApp {
    val tema: Flow<ModoTema>

    suspend fun cambiarTema(modo: ModoTema)

    /** Si ya se le pidió el permiso de notificaciones (se pide una sola vez, tras el primer reporte). */
    val notificacionesPreguntadas: Flow<Boolean>

    suspend fun marcarNotificacionesPreguntadas()
}
