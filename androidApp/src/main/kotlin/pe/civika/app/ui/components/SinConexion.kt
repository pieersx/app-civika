package pe.civika.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import pe.civika.app.R
import pe.civika.app.ui.theme.CivikaTheme
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * Aviso «Sin conexión» con la antigüedad de la última copia guardada (RNF-11, ADR-24): «Datos de hace X min». La
 * antigüedad se calcula al dibujarse: Home la recalcula al volver a la pantalla (refresca en `ON_RESUME`) y el mapa al
 * reintentar.
 */
@Composable
fun AvisoSinConexion(guardadaEn: Instant, onReintentar: () -> Unit, modifier: Modifier = Modifier, reintentando: Boolean = false) {
    AvisoSinConexion(textoAntiguedad(guardadaEn), onReintentar, modifier, reintentando)
}

/**
 * Aviso «Sin conexión» del sistema de diseño: ícono de wifi tachado, título en negrita y debajo [detalle] con
 * «Reintentar». Contorno en tinta suave, no en color de alerta. Lo dice con palabras y no solo con el ícono, y
 * TalkBack lo anuncia al aparecer.
 */
@Composable
fun AvisoSinConexion(detalle: String, onReintentar: () -> Unit, modifier: Modifier = Modifier, reintentando: Boolean = false) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, CivikaTheme.colores.tintaSuave),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Rounded.WifiOff, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(24.dp))
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                Text(stringResource(R.string.sin_conexion_titulo), style = MaterialTheme.typography.titleMedium)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(detalle, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    CivikaTextButton(stringResource(R.string.reintentar), onReintentar, habilitado = !reintentando)
                }
            }
        }
    }
}

@Composable
private fun textoAntiguedad(guardadaEn: Instant): String {
    val minutos = (Clock.System.now() - guardadaEn).inWholeMinutes.coerceAtLeast(0)
    return when {
        minutos < 1 -> stringResource(R.string.sin_conexion_aviso_momento)
        minutos < 60 -> stringResource(R.string.sin_conexion_aviso_minutos, minutos.toInt())
        minutos < 60 * 24 -> (minutos / 60).toInt().let { pluralStringResource(R.plurals.sin_conexion_aviso_horas, it, it) }
        else -> (minutos / (60 * 24)).toInt().let { pluralStringResource(R.plurals.sin_conexion_aviso_dias, it, it) }
    }
}
