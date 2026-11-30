package pe.civika.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import pe.civika.app.R
import kotlin.time.Clock
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.time.Instant

private val ZONA_LIMA: ZoneId = ZoneId.of("America/Lima")
/** Español de Perú: el de las fechas y las cifras de la app. */
val LOCALE_PERU: Locale = Locale.forLanguageTag("es-PE")
private val FORMATO = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", LOCALE_PERU)

/** «13 nov 2026, 14:03», siempre en hora de Lima: es la hora que cuentan los plazos y los días abiertos. */
fun formatearFecha(fecha: Instant): String =
    FORMATO.format(java.time.Instant.ofEpochSecond(fecha.epochSeconds).atZone(ZONA_LIMA))

@Composable
fun rememberFecha(fecha: Instant): String = remember(fecha) { formatearFecha(fecha) }

/** «hace un momento», «hace 3 min», «hace 2 horas», «hace 1 día». Se calcula al dibujarse. */
@Composable
fun textoHace(fecha: Instant): String {
    val minutos = (Clock.System.now() - fecha).inWholeMinutes.coerceAtLeast(0)
    return when {
        minutos < 1 -> stringResource(R.string.hace_momento)
        minutos < 60 -> stringResource(R.string.hace_minutos, minutos.toInt())
        minutos < 60 * 24 -> (minutos / 60).toInt().let { pluralStringResource(R.plurals.hace_horas, it, it) }
        else -> (minutos / (60 * 24)).toInt().let { pluralStringResource(R.plurals.hace_dias, it, it) }
    }
}
