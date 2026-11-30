package pe.civika.app.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Pide redibujar el widget de la pantalla de inicio (ADR-25). Interfaz para poder sustituirla en pruebas. */
fun interface ActualizadorWidget {
    fun actualizar()
}

class ActualizadorGlance(private val contexto: Context, private val alcance: CoroutineScope) : ActualizadorWidget {
    override fun actualizar() {
        alcance.launch {
            try {
                // Sin widgets en la pantalla de inicio no hace nada.
                CivikaWidget().updateAll(contexto)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // El widget es un extra: si el sistema rechaza la actualización, la app sigue igual.
            }
        }
    }
}
