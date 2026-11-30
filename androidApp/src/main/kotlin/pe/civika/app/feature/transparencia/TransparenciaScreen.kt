package pe.civika.app.feature.transparencia

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.viewmodel.koinViewModel
import pe.civika.app.R
import pe.civika.app.ui.components.BarraSuperior
import pe.civika.app.ui.components.CargandoEsqueleto
import pe.civika.app.ui.components.EstadoError
import pe.civika.app.ui.components.EstadoVacio
import pe.civika.app.ui.components.encabezado
import pe.civika.app.ui.components.mensaje
import pe.civika.app.ui.theme.CivikaTheme
import pe.civika.shared.domain.CifrasZona
import pe.civika.shared.domain.IndicadorPublico
import java.text.NumberFormat
import java.util.Locale

private val LOCALE_PERU = Locale.forLanguageTag("es-PE")

/** Se ve en lugar de la cifra; TalkBack lee «Aún sin resueltos». */
private const val SIN_DATO = "–"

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
                is TransparenciaUiState.Error -> EstadoError(e.error.mensaje(), viewModel::reintentar)
                TransparenciaUiState.Vacio -> EstadoVacio(
                    icono = Icons.Rounded.BarChart,
                    titulo = stringResource(R.string.transparencia_vacio_titulo),
                    texto = stringResource(R.string.transparencia_vacio_texto),
                )
                is TransparenciaUiState.Listo -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        Text(
                            stringResource(R.string.transparencia_intro),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    items(e.zonas, key = { it.zona }) { TarjetaZona(it) }
                }
            }
        }
    }
}

@Composable
private fun TarjetaZona(indicador: IndicadorPublico) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, CivikaTheme.colores.borde),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(indicador.zona, style = MaterialTheme.typography.titleMedium, modifier = Modifier.encabezado())
            val cifras = indicador.cifras
            if (cifras == null) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.transparencia_insuficiente_titulo), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(R.string.transparencia_insuficiente_texto),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Cifras(cifras)
            }
        }
    }
}

@Composable
private fun Cifras(cifras: CifrasZona) {
    val sinResueltos = stringResource(R.string.transparencia_sin_resueltos)
    val tiempo = cifras.tiempoPromedioDias?.let {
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
                leido = tiempo ?: sinResueltos,
                modifier = Modifier.weight(1f),
            )
            Indicador(
                etiqueta = stringResource(R.string.transparencia_plazo),
                valor = plazo ?: SIN_DATO,
                leido = plazo ?: sinResueltos,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** TalkBack lee «etiqueta: valor con su unidad» en un solo foco, p. ej. «Recibidos: 6 incidentes». */
@Composable
private fun Indicador(etiqueta: String, valor: String, leido: String, modifier: Modifier) {
    val descripcion = stringResource(R.string.transparencia_cd_indicador, etiqueta, leido)
    Column(
        modifier = modifier
            .fillMaxHeight()
            .clearAndSetSemantics { contentDescription = descripcion },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(valor, style = MaterialTheme.typography.headlineSmall)
        Text(etiqueta, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Como el panel (`toLocaleString('es-PE', { maximumFractionDigits: 1 })`): 9.3 y 4, no 4.0. */
private fun decimal(valor: Double): String =
    NumberFormat.getNumberInstance(LOCALE_PERU).apply { maximumFractionDigits = 1 }.format(valor)
