package pe.civika.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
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
 * «Sin conexión · datos de hace X min»: lo que se ve es la última copia guardada (RNF-11, ADR-24). Lo dice con
 * palabras y no solo con el ícono, TalkBack lo anuncia al aparecer y deja reintentar. La antigüedad se calcula al
 * dibujarse: Home la recalcula al volver a la pantalla (refresca en `ON_RESUME`) y el mapa al reintentar.
 */
@Composable
fun AvisoSinConexion(guardadaEn: Instant, onReintentar: () -> Unit, modifier: Modifier = Modifier, reintentando: Boolean = false) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, CivikaTheme.colores.borde),
    ) {
        Row(
            modifier = Modifier.heightIn(min = 48.dp).padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            Text(
                textoAntiguedad(guardadaEn),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f).padding(vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
            )
            CivikaTextButton(stringResource(R.string.reintentar), onReintentar, habilitado = !reintentando)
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
