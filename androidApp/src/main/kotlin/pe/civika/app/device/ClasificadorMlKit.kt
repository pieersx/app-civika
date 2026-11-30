package pe.civika.app.device

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabel
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import pe.civika.shared.domain.EtiquetaImagen
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * ML Kit Image Labeling con el modelo base empaquetado en la app (ADR-13): corre en el celular, sin red y sin API key.
 * La foto no se envía a ningún servicio.
 */
class ClasificadorMlKit(private val contexto: Context) : ClasificadorImagen {

    // El modelo se carga la primera vez que se clasifica una foto, no al abrir la app.
    private val etiquetador by lazy { ImageLabeling.getClient(ImageLabelerOptions.DEFAULT_OPTIONS) }

    override suspend fun etiquetar(ruta: String): List<EtiquetaImagen> {
        val imagen = withContext(Dispatchers.IO) { InputImage.fromFilePath(contexto, Uri.fromFile(File(ruta))) }
        // La sugerencia es un extra: si tarda demasiado, el ciudadano sigue sin ella.
        val etiquetas = withTimeoutOrNull(TIEMPO_MAXIMO_MS) { procesar(imagen) } ?: return emptyList()
        return etiquetas.map { EtiquetaImagen(it.text, it.confidence) }
    }

    // ML Kit no permite cancelar `process()`: si se agota el tiempo o el ciudadano cambia la foto, esa clasificación
    // termina por su cuenta y su resultado se descarta. El etiquetador vive lo que la app (es un `single` de Koin).
    private suspend fun procesar(imagen: InputImage): List<ImageLabel> = suspendCancellableCoroutine { continuacion ->
        etiquetador.process(imagen)
            .addOnSuccessListener { if (continuacion.isActive) continuacion.resume(it) }
            .addOnFailureListener { if (continuacion.isActive) continuacion.resumeWithException(it) }
    }

    private companion object {
        const val TIEMPO_MAXIMO_MS = 5_000L
    }
}
