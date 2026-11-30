package pe.civika.app.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.viewmodel.koinViewModel
import pe.civika.app.R
import pe.civika.app.ui.components.AvisoDemostracion
import pe.civika.app.ui.components.AvisoSinConexion
import pe.civika.app.ui.components.CargandoEsqueleto
import pe.civika.app.ui.components.ChipFiltro
import pe.civika.app.ui.components.CivikaTextButton
import pe.civika.app.ui.components.EstadoError
import pe.civika.app.ui.components.EstadoVacio
import pe.civika.app.ui.components.LOCALE_PERU
import pe.civika.app.ui.components.SenalEstado
import pe.civika.app.ui.components.TarjetaEnlace
import pe.civika.app.ui.components.encabezado
import pe.civika.app.ui.components.mensaje
import pe.civika.app.ui.theme.CivikaTheme
import pe.civika.shared.domain.Incidente
import pe.civika.shared.domain.IncidenteCercano
import java.text.NumberFormat
import kotlin.math.roundToInt

/** Tablero `Inicio` del lienzo de mockups. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onAbrirIncidente: (String) -> Unit,
    onNotificaciones: () -> Unit,
    onIniciarSesion: () -> Unit,
    onReportar: () -> Unit,
    onTransparencia: () -> Unit,
    onVerMapa: () -> Unit,
    viewModel: HomeViewModel = koinViewModel(),
) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    // Al volver de Notificaciones el contador de no leídas se actualiza.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (viewModel.estado.value is HomeUiState.Listo) viewModel.refrescar() }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        when (val e = estado) {
            HomeUiState.Cargando -> {
                Cabecera(zona = null, nombre = null, noLeidas = 0, conSesion = false, onNotificaciones, onIniciarSesion)
                CargandoEsqueleto()
            }
            is HomeUiState.Error -> {
                Cabecera(zona = null, nombre = null, noLeidas = 0, conSesion = false, onNotificaciones, onIniciarSesion)
                EstadoError(e.error.mensaje(), onReintentar = viewModel::refrescar)
            }
            is HomeUiState.Listo -> PullToRefreshBox(
                isRefreshing = e.refrescando,
                onRefresh = viewModel::refrescar,
                modifier = Modifier.fillMaxSize(),
            ) {
                Contenido(e, onAbrirIncidente, onNotificaciones, onIniciarSesion, onReportar, onTransparencia, onVerMapa, viewModel)
            }
        }
    }
}

@Composable
private fun Contenido(
    e: HomeUiState.Listo,
    onAbrirIncidente: (String) -> Unit,
    onNotificaciones: () -> Unit,
    onIniciarSesion: () -> Unit,
    onReportar: () -> Unit,
    onTransparencia: () -> Unit,
    onVerMapa: () -> Unit,
    viewModel: HomeViewModel,
) {
    val cercanos = e.cercanos
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("lista_inicio"),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { Cabecera(e.zona, e.nombre, e.noLeidas, conSesion = e.nombre != null, onNotificaciones, onIniciarSesion) }
        e.guardadaEn?.let { guardadaEn ->
            item { AvisoSinConexion(guardadaEn, viewModel::refrescar, Modifier.padding(horizontal = 16.dp), reintentando = e.refrescando) }
        }
        item { AvisoDemostracion(Modifier.padding(horizontal = 16.dp)) }
        e.enCurso?.let { mio ->
            item {
                Text(
                    stringResource(R.string.inicio_en_curso),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp).encabezado(),
                )
            }
            item { TarjetaEnCurso(mio, onClick = { onAbrirIncidente(mio.id) }, Modifier.padding(horizontal = 16.dp)) }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.inicio_cerca),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f).encabezado(),
                )
                CivikaTextButton(stringResource(R.string.inicio_ver_mapa), onVerMapa)
            }
        }
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    ChipFiltro(
                        texto = stringResource(R.string.inicio_todos),
                        seleccionado = e.filtro == null,
                        onClick = { viewModel.elegirCategoria(null) },
                        icono = if (e.filtro == null) Icons.Rounded.Check else null,
                    )
                }
                items(e.categorias, key = { it.id }) { categoria ->
                    val elegida = e.filtro == categoria.id
                    ChipFiltro(
                        texto = categoria.nombre,
                        seleccionado = elegida,
                        onClick = { viewModel.elegirCategoria(categoria.id) },
                        icono = if (elegida) Icons.Rounded.Check else null,
                    )
                }
            }
        }
        if (cercanos.isEmpty()) {
            item {
                EstadoVacio(
                    icono = Icons.Rounded.CheckCircle,
                    titulo = stringResource(R.string.inicio_vacio_titulo),
                    texto = stringResource(R.string.inicio_vacio_texto),
                    accion = stringResource(R.string.reportar_problema),
                    onAccion = onReportar,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            }
        } else {
            items(cercanos, key = { it.incidente.id }) { cercano ->
                TarjetaCercana(cercano, onClick = { onAbrirIncidente(cercano.incidente.id) }, Modifier.padding(horizontal = 16.dp))
            }
        }
        item {
            TarjetaEnlace(stringResource(R.string.transparencia_abrir), onTransparencia, Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        }
    }
}

@Composable
private fun Cabecera(
    zona: String?,
    nombre: String?,
    noLeidas: Int,
    conSesion: Boolean,
    onNotificaciones: () -> Unit,
    onIniciarSesion: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            if (zona != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Rounded.Place, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                    Text(zona, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text(
                text = if (nombre != null) stringResource(R.string.inicio_saludo, nombre.substringBefore(' ')) else stringResource(R.string.inicio_saludo_anonimo),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.encabezado(),
            )
        }
        if (conSesion) {
            val descripcion = if (noLeidas > 0) {
                pluralStringResource(R.plurals.cd_notificaciones_sin_leer, noLeidas, noLeidas)
            } else {
                stringResource(R.string.cd_notificaciones)
            }
            IconButton(onClick = onNotificaciones, modifier = Modifier.semantics { contentDescription = descripcion }) {
                BadgedBox(badge = { if (noLeidas > 0) Badge { Text(if (noLeidas > 9) "9+" else noLeidas.toString()) } }) {
                    Icon(Icons.Rounded.Notifications, contentDescription = null)
                }
            }
        } else if (nombre == null) {
            CivikaTextButton(stringResource(R.string.iniciar_sesion), onIniciarSesion)
        }
    }
}

/** «Tu reporte en curso»: estado con su señal, título y el avance contra el plazo objetivo de la categoría. */
@Composable
private fun TarjetaEnCurso(incidente: Incidente, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val plazo = incidente.categoria.plazoObjetivoDias
    // El día de hoy cuenta: un reporte de hoy va en el día 1.
    val dia = incidente.diasAbierto + 1
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, CivikaTheme.colores.borde),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SenalEstado(incidente.estado)
            Text(incidente.titulo, style = MaterialTheme.typography.titleMedium)
            LinearProgressIndicator(
                progress = { (dia.toFloat() / plazo).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(8.dp).clearAndSetSemantics {},
                color = MaterialTheme.colorScheme.secondary,
                trackColor = CivikaTheme.colores.borde,
                drawStopIndicator = {},
                gapSize = 0.dp,
            )
            Text(
                stringResource(
                    R.string.inicio_plazo_apoyos,
                    stringResource(R.string.inicio_plazo, dia, plazo),
                    pluralStringResource(R.plurals.apoyos_n, incidente.apoyos, incidente.apoyos),
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Fila de «Cerca de ti»: miniatura, estado con su señal, título y «categoría · a X m · N apoyos». */
@Composable
private fun TarjetaCercana(cercano: IncidenteCercano, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val incidente = cercano.incidente
    val meta = listOfNotNull(
        incidente.categoria.nombre,
        cercano.distanciaM?.let { textoDistancia(it) },
        pluralStringResource(R.plurals.apoyos_n, incidente.apoyos, incidente.apoyos),
    ).joinToString(" · ")
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, CivikaTheme.colores.borde),
    ) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(72.dp).background(CivikaTheme.colores.borde, MaterialTheme.shapes.small),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Image, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SenalEstado(incidente.estado)
                Text(incidente.titulo, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(meta, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** «a 250 m» hasta el kilómetro; desde ahí «a 1,2 km». Se redondea a 10 m: la ubicación pública ya es aproximada. */
@Composable
private fun textoDistancia(metros: Double): String =
    if (metros < 1000) {
        stringResource(R.string.inicio_distancia_m, ((metros / 10).roundToInt() * 10).coerceAtLeast(10))
    } else {
        val km = NumberFormat.getNumberInstance(LOCALE_PERU).apply { maximumFractionDigits = 1 }.format(metros / 1000)
        stringResource(R.string.inicio_distancia_km, km)
    }
