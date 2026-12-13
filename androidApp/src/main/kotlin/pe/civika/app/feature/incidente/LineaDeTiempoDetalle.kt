package pe.civika.app.feature.incidente

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import pe.civika.app.R
import pe.civika.app.ui.components.BotonAvisoPiloto
import pe.civika.app.ui.components.encabezado
import pe.civika.app.ui.components.rememberFecha
import pe.civika.app.ui.theme.CivikaTheme
import pe.civika.shared.domain.Estado
import pe.civika.shared.domain.Familia

/**
 * Seguimiento del reporte (ADR-26): pasos verticales con a quién se derivó y el plazo junto al paso actual. Los
 * cumplidos llevan un check y su fecha, el actual un punto relleno y los pendientes un círculo vacío: la forma y el
 * texto dicen el estado, no solo el color. TalkBack la recorre como una lista.
 */
@Composable
fun LineaDeTiempoDetalle(pasos: List<PasoLinea>, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            stringResource(R.string.detalle_seguimiento),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.encabezado(),
        )
        Column(Modifier.semantics { collectionInfo = CollectionInfo(rowCount = pasos.size, columnCount = 1) }) {
            pasos.forEachIndexed { indice, paso -> FilaPaso(paso, indice, ultimo = indice == pasos.lastIndex) }
        }
    }
}

@Composable
private fun FilaPaso(paso: PasoLinea, indice: Int, ultimo: Boolean) {
    val titulo = tituloDe(paso)
    val fecha = paso.fecha?.let { rememberFecha(it) }
    val plazo = paso.plazo?.let { textoPlazo(it) }
    val descripcion = when (paso.estado) {
        EstadoPaso.CUMPLIDO -> stringResource(R.string.linea_cd_cumplido, titulo, fecha.orEmpty())
        EstadoPaso.ACTUAL -> stringResource(R.string.linea_cd_actual, titulo, listOfNotNull(fecha, plazo).joinToString(". "))
        EstadoPaso.PENDIENTE -> stringResource(R.string.linea_cd_pendiente, titulo)
    }
    val linea = CivikaTheme.colores.borde
    // La «i» del aviso de piloto (ADR-12) va fuera de la fila con la semántica limpia, para que TalkBack la encuentre.
    val entidad = paso.entidad.takeIf { paso.tipo == TipoPaso.DERIVADO }
    Row(Modifier.fillMaxWidth()) {
        FilaPasoContenido(paso, indice, ultimo, titulo, fecha, plazo, descripcion, linea, Modifier.weight(1f))
        if (entidad != null) BotonAvisoPiloto(entidad, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun FilaPasoContenido(
    paso: PasoLinea,
    indice: Int,
    ultimo: Boolean,
    titulo: String,
    fecha: String?,
    plazo: String?,
    descripcion: String,
    linea: Color,
    modifier: Modifier,
) {
    Row(
        modifier
            .height(IntrinsicSize.Min)
            .heightIn(min = 48.dp)
            // Una sola lectura por paso, con su estado en palabras; el título queda como texto para buscarlo.
            .clearAndSetSemantics {
                contentDescription = descripcion
                text = AnnotatedString(titulo)
                collectionItemInfo = CollectionItemInfo(rowIndex = indice, rowSpan = 1, columnIndex = 0, columnSpan = 1)
            },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.width(28.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Marca(paso.estado)
            if (!ultimo) {
                Box(
                    Modifier
                        .width(2.dp)
                        .weight(1f)
                        .background(if (paso.estado == EstadoPaso.CUMPLIDO) MaterialTheme.colorScheme.secondary else linea),
                )
            }
        }
        Column(Modifier.weight(1f).padding(bottom = if (ultimo) 0.dp else 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                titulo,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (paso.estado == EstadoPaso.ACTUAL) FontWeight.Bold else null,
                // Atenuado pero legible: onSurfaceVariant cumple AA sobre el fondo.
                color = if (paso.estado == EstadoPaso.PENDIENTE) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            if (fecha != null) {
                Text(fecha, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (paso.plazo != null && plazo != null) LineaPlazo(paso.plazo, plazo)
        }
    }
}

/** Cumplido: círculo relleno con check. Actual: anillo con punto. Pendiente: círculo vacío. */
@Composable
private fun Marca(estado: EstadoPaso) {
    val verde = MaterialTheme.colorScheme.secondary
    when (estado) {
        EstadoPaso.CUMPLIDO -> Box(Modifier.size(24.dp).background(verde, CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondary, modifier = Modifier.size(16.dp))
        }
        EstadoPaso.ACTUAL -> Box(Modifier.size(24.dp).border(3.dp, verde, CircleShape), contentAlignment = Alignment.Center) {
            Box(Modifier.size(10.dp).background(verde, CircleShape))
        }
        EstadoPaso.PENDIENTE -> Box(Modifier.size(24.dp).border(2.dp, CivikaTheme.colores.tintaSuave, CircleShape))
    }
}

@Composable
private fun LineaPlazo(plazo: Plazo, texto: String) {
    val color: Color = when (plazo) {
        is Plazo.Vencido -> MaterialTheme.colorScheme.error
        is Plazo.ResueltoEn -> CivikaTheme.colores.estado(Familia.RESUELTO).texto
        is Plazo.Quedan -> MaterialTheme.colorScheme.secondary
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(if (plazo is Plazo.ResueltoEn) Icons.Rounded.Check else Icons.Rounded.Schedule, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
        Text(texto, style = MaterialTheme.typography.labelLarge, color = color)
    }
}

@Composable
private fun tituloDe(paso: PasoLinea): String = when (paso.tipo) {
    TipoPaso.REPORTADO -> Estado.REPORTADO.etiqueta
    TipoPaso.DERIVADO -> paso.entidad?.let { stringResource(R.string.linea_derivado_a, it) } ?: Estado.DERIVADO.etiqueta
    TipoPaso.EN_REVISION -> Estado.EN_REVISION.etiqueta
    TipoPaso.EN_ATENCION -> Estado.EN_ATENCION.etiqueta
    TipoPaso.RESUELTO -> Estado.RESUELTO.etiqueta
    TipoPaso.RECHAZADO -> Estado.RECHAZADO.etiqueta
}

@Composable
private fun textoPlazo(plazo: Plazo): String = when (plazo) {
    is Plazo.Quedan -> if (plazo.dias == 0) stringResource(R.string.linea_vence_hoy) else pluralStringResource(R.plurals.linea_quedan, plazo.dias, plazo.dias)
    is Plazo.Vencido -> pluralStringResource(R.plurals.linea_vencido, plazo.dias, plazo.dias)
    is Plazo.ResueltoEn -> pluralStringResource(R.plurals.linea_resuelto_en, plazo.dias, plazo.dias)
}
