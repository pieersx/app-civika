package pe.civika.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pe.civika.app.R
import pe.civika.app.ui.theme.CivikaTheme
import pe.civika.shared.domain.Incidente
import java.text.NumberFormat
import kotlin.math.roundToInt

@Composable
fun textoDias(dias: Int): String =
    if (dias <= 0) stringResource(R.string.dias_hoy) else pluralStringResource(R.plurals.dias_abierto, dias, dias)

/** «a 250 m» hasta el kilómetro; desde ahí «a 1,2 km». Se redondea a 10 m: la ubicación pública ya es aproximada. */
@Composable
fun textoDistancia(metros: Double): String =
    if (metros < 1000) {
        stringResource(R.string.inicio_distancia_m, ((metros / 10).roundToInt() * 10).coerceAtLeast(10))
    } else {
        val km = NumberFormat.getNumberInstance(LOCALE_PERU).apply { maximumFractionDigits = 1 }.format(metros / 1000)
        stringResource(R.string.inicio_distancia_km, km)
    }

/**
 * Línea secundaria de una tarjeta (ADR-26): «Categoría · UNMSM · a 200 m» con el ícono de la categoría y, a la
 * derecha, los apoyos con su ícono. Sin entidad (en revisión) o sin distancia, esa parte se omite.
 */
@Composable
fun MetaIncidente(incidente: Incidente, modifier: Modifier = Modifier, distanciaM: Double? = null) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(
            incidente.categoria.icono(),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Text(
            listOfNotNull(incidente.categoria.nombre, incidente.entidadCorta, distanciaM?.let { textoDistancia(it) }).joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(Icons.Rounded.ThumbUp, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
        Text(incidente.apoyos.toString(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Lo que lee TalkBack de una tarjeta, en una sola frase: estado, título, categoría con quién la atiende, distancia,
 * apoyos y si venció el plazo. Los números sueltos de [MetaIncidente] no se leerían bien por separado.
 */
@Composable
fun descripcionIncidente(incidente: Incidente, distanciaM: Double? = null, extra: String? = null): String = listOfNotNull(
    stringResource(R.string.cd_estado, incidente.estado.etiqueta),
    incidente.titulo,
    incidente.entidadCorta?.let { stringResource(R.string.tarjeta_cd_atiende, incidente.categoria.nombre, it) } ?: incidente.categoria.nombre,
    distanciaM?.let { textoDistancia(it) },
    pluralStringResource(R.plurals.apoyos_n, incidente.apoyos, incidente.apoyos),
    stringResource(R.string.plazo_vencido).takeIf { incidente.plazoVencido },
    extra,
).joinToString(". ")

/**
 * Tarjeta de un problema, la misma en todas las listas (ADR-26): miniatura, estado con su señal, título, categoría con
 * su entidad (y la distancia) y los apoyos.
 */
@Composable
fun TarjetaIncidente(
    incidente: Incidente,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    distanciaM: Double? = null,
    /** URL firmada de la portada; `null` mientras no llega o si no tiene foto (se ve el ícono de la categoría). */
    urlPortada: String? = null,
    /** Lo que dice [extra] en palabras, para TalkBack. */
    descripcionExtra: String? = null,
    extra: @Composable (() -> Unit)? = null,
) {
    val descripcion = descripcionIncidente(incidente, distanciaM, descripcionExtra)
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().semantics { contentDescription = descripcion },
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, CivikaTheme.colores.borde),
    ) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MiniaturaIncidente(incidente.categoria, incidente.fotoPortada, urlPortada)
            ContenidoTarjeta(incidente, distanciaM, extra, Modifier.weight(1f))
        }
    }
}

@Composable
private fun ContenidoTarjeta(
    incidente: Incidente,
    distanciaM: Double?,
    extra: @Composable (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SenalEstado(incidente.estado)
            Spacer(Modifier.weight(1f))
            if (incidente.plazoVencido) {
                Icon(
                    Icons.Rounded.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    stringResource(R.string.plazo_vencido),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        Text(incidente.titulo, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        MetaIncidente(incidente, distanciaM = distanciaM)
        extra?.invoke()
    }
}
