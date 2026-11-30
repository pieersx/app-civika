package pe.civika.app.feature.transparencia

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.viewmodel.koinViewModel
import pe.civika.app.R
import pe.civika.app.ui.components.BarraSuperior
import pe.civika.app.ui.components.CargandoEsqueleto
import pe.civika.app.ui.components.ChipFiltro
import pe.civika.app.ui.components.EstadoError
import pe.civika.app.ui.components.EstadoVacio
import pe.civika.app.ui.components.LOCALE_PERU
import pe.civika.app.ui.components.encabezado
import pe.civika.app.ui.components.mensaje
import pe.civika.app.ui.theme.CivikaTheme
import pe.civika.shared.domain.CifrasZona
import pe.civika.shared.domain.IndicadorPublico
import java.text.NumberFormat

/** Se ve en lugar de la cifra; TalkBack lee «Aún sin resueltos». */
private const val SIN_DATO = "–"

/** Tableros `IndicadoresPublicos` y `TransparenciaEstados` del lienzo de mockups. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransparenciaScreen(onVolver: () -> Unit, viewModel: TransparenciaViewModel = koinViewModel()) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()

    Scaffold(
        topBar = { BarraSuperior(titulo = stringResource(R.string.transparencia_titulo), onVolver = onVolver) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { relleno ->
        Box(Modifier.fillMaxSize().padding(relleno)) {
            when (val e = estado) {
                TransparenciaUiState.Cargando -> CargandoEsqueleto()
                is TransparenciaUiState.Error -> EstadoError(
                    mensaje = e.error.mensaje(),
                    onReintentar = viewModel::reintentar,
                    titulo = stringResource(R.string.transparencia_error_titulo),
                )
                TransparenciaUiState.Vacio -> EstadoVacio(
                    icono = Icons.Rounded.Map,
                    titulo = stringResource(R.string.transparencia_vacio_titulo),
                    texto = stringResource(R.string.transparencia_vacio_texto),
                )
                is TransparenciaUiState.Listo -> Contenido(e, viewModel::elegirZona)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Contenido(estado: TransparenciaUiState.Listo, onElegir: (String) -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.transparencia_encabezado), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.encabezado())
            Text(
                stringResource(R.string.transparencia_subtitulo),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            estado.zonas.forEach { zona ->
                val elegida = zona.zona == estado.elegida.zona
                ChipFiltro(
                    texto = zona.zona,
                    seleccionado = elegida,
                    onClick = { onElegir(zona.zona) },
                    icono = if (elegida) Icons.Rounded.Check else null,
                )
            }
        }
        val cifras = estado.elegida.cifras
        if (cifras == null) DatosInsuficientes() else Cifras(cifras)
    }
}

@Composable
private fun DatosInsuficientes() {
    Card(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, CivikaTheme.colores.borde),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                Modifier.size(48.dp).background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.BarChart, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
            }
            Text(
                stringResource(R.string.transparencia_insuficiente_titulo),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            Text(
                stringResource(R.string.transparencia_insuficiente_texto),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun Cifras(cifras: CifrasZona) {
    val sinResueltos = stringResource(R.string.transparencia_sin_resueltos)
    val tiempo = cifras.tiempoPromedioDias?.let { decimal(it) }
    val tiempoLeido = cifras.tiempoPromedioDias?.let {
        pluralStringResource(R.plurals.transparencia_dias, if (it == 1.0) 1 else 2, decimal(it))
    }
    val plazo = cifras.pctDentroPlazo?.let { stringResource(R.string.transparencia_porcentaje, decimal(it)) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Indicador(
                etiqueta = stringResource(R.string.transparencia_recibidos),
                valor = cifras.recibidos.toString(),
                leido = pluralStringResource(R.plurals.transparencia_incidentes, cifras.recibidos, cifras.recibidos),
                modifier = Modifier.weight(1f),
            )
            Indicador(
                etiqueta = stringResource(R.string.transparencia_resueltos),
                valor = cifras.resueltos.toString(),
                leido = pluralStringResource(R.plurals.transparencia_incidentes, cifras.resueltos, cifras.resueltos),
                modifier = Modifier.weight(1f),
            )
        }
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Indicador(
                etiqueta = stringResource(R.string.transparencia_tiempo),
                valor = tiempo ?: SIN_DATO,
                leido = tiempoLeido ?: sinResueltos,
                modifier = Modifier.weight(1f),
            )
            Indicador(
                etiqueta = stringResource(R.string.transparencia_plazo),
                valor = plazo ?: SIN_DATO,
                leido = plazo ?: sinResueltos,
                modifier = Modifier.weight(1f),
            )
        }
        if (cifras.tiempoPromedioDias == null) {
            Text(
                stringResource(R.string.transparencia_sin_resueltos_nota),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Tarjeta de indicador del sistema de diseño: cifra en Bricolage 28/36 y etiqueta 14/20 en negrita. TalkBack lee
 * «etiqueta: valor con su unidad» en un solo foco, p. ej. «Incidentes recibidos: 6 incidentes».
 */
@Composable
private fun Indicador(etiqueta: String, valor: String, leido: String, modifier: Modifier) {
    val descripcion = stringResource(R.string.transparencia_cd_indicador, etiqueta, leido)
    Card(
        modifier = modifier.fillMaxHeight().clearAndSetSemantics { contentDescription = descripcion },
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, CivikaTheme.colores.borde),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(valor, style = MaterialTheme.typography.headlineMedium)
            Text(etiqueta, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Como el panel (`toLocaleString('es-PE', { maximumFractionDigits: 1 })`): 9,3 y 4, no 4,0. */
private fun decimal(valor: Double): String =
    NumberFormat.getNumberInstance(LOCALE_PERU).apply { maximumFractionDigits = 1 }.format(valor)
