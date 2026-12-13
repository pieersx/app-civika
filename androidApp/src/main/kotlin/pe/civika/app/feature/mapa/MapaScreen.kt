package pe.civika.app.feature.mapa

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FilterAltOff
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.maps.android.compose.rememberCameraPositionState
import org.koin.compose.viewmodel.koinViewModel
import pe.civika.app.R
import pe.civika.app.device.UbicacionProvider
import pe.civika.app.ui.components.AvisoSinConexion
import pe.civika.app.ui.components.BotonPrincipal
import pe.civika.app.ui.components.CargandoEsqueleto
import pe.civika.app.ui.components.ChipFiltro
import pe.civika.app.ui.components.EstadoError
import pe.civika.app.ui.components.EstadoVacio
import pe.civika.app.ui.components.SenalEstado
import pe.civika.app.ui.components.TarjetaIncidente
import pe.civika.app.ui.components.MiniaturaIncidente
import pe.civika.app.ui.components.urlDe
import pe.civika.app.ui.components.glifo
import pe.civika.app.ui.components.icono
import pe.civika.app.ui.components.mensaje
import pe.civika.app.ui.components.textoDias
import pe.civika.app.ui.theme.CivikaTheme
import pe.civika.shared.domain.Coordenada
import pe.civika.shared.domain.Familia
import pe.civika.shared.domain.Incidente
import pe.civika.shared.domain.ZonaPiloto

/** Pide al mapa que se centre en un punto. [id] distingue dos pedidos al mismo punto. */
data class Centrado(val punto: Coordenada, val id: Int)

private val FAMILIAS_FILTRABLES = listOf(Familia.ABIERTO, Familia.EN_ATENCION, Familia.RESUELTO)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapaScreen(
    onAbrirIncidente: (String) -> Unit,
    viewModel: MapaViewModel = koinViewModel(),
    ubicacion: UbicacionProvider = koinInject(),
) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    // La pestaña conserva su estado al cambiar de pestaña (la navegación lo guarda): al volver a verse, la lista se
    // pide de nuevo para que aparezca lo reportado mientras tanto. El mapa, su cámara y los filtros no se tocan.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.alVolverALaPantalla() }
    val contexto = LocalContext.current
    val alcance = rememberCoroutineScope()
    val avisos = remember { SnackbarHostState() }
    var miUbicacion by remember { mutableStateOf<Coordenada?>(null) }
    var centrado by remember { mutableStateOf<Centrado?>(null) }
    val mensajeNegado = stringResource(R.string.mapa_permiso_ubicacion_negado)
    val mensajeNoDisponible = stringResource(R.string.mapa_ubicacion_no_disponible)
    // Alto real de los filtros (y del aviso sin conexión) que van encima, para que la lista no quede debajo.
    val densidad = LocalDensity.current
    var altoSuperior by remember { mutableStateOf(0.dp) }

    // Si reintentar falla con datos ya en pantalla, se avisa sin tapar la lista.
    val mensajeError = estado.error?.mensaje()
    LaunchedEffect(estado.error) {
        if (mensajeError != null && estado.todos.isNotEmpty()) avisos.showSnackbar(mensajeError)
    }

    fun buscarUbicacion() {
        alcance.launch {
            val u = ubicacion.ubicacionActual()
            if (u == null) {
                avisos.showSnackbar(mensajeNoDisponible)
            } else {
                val punto = Coordenada(u.latitud, u.longitud)
                miUbicacion = punto
                centrado = Centrado(punto, (centrado?.id ?: 0) + 1)
            }
        }
    }

    // El permiso se pide en el momento de tocar «mi ubicación», no al abrir la app.
    val pedirPermiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { resultado ->
        if (resultado.values.any { it }) buscarUbicacion() else alcance.launch { avisos.showSnackbar(mensajeNegado) }
    }

    fun alTocarMiUbicacion() {
        val concedido = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION).any {
            ContextCompat.checkSelfPermission(contexto, it) == PackageManager.PERMISSION_GRANTED
        }
        if (concedido) buscarUbicacion() else pedirPermiso.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    Box(Modifier.fillMaxSize()) {
        when {
            estado.cargando && estado.todos.isEmpty() -> CargandoEsqueleto(Modifier.statusBarsPadding().padding(top = 64.dp))
            estado.error != null && estado.todos.isEmpty() -> EstadoError(estado.error!!.mensaje(), viewModel::cargar)
            estado.verComoLista -> ListaDelMapa(
                incidentes = estado.visibles,
                portadas = estado.portadas,
                onAbrir = onAbrirIncidente,
                onQuitarFiltros = viewModel::limpiarFiltros,
                margenSuperior = altoSuperior + 8.dp,
            )
            else -> MapaIncidentes(
                incidentes = estado.visibles,
                miUbicacion = miUbicacion,
                centrar = centrado,
                onIncidenteTocado = viewModel::seleccionar,
                modifier = Modifier.fillMaxSize(),
            )
        }

        Column(
            Modifier
                .align(Alignment.TopStart)
                .onSizeChanged { altoSuperior = with(densidad) { it.height.toDp() } }
                .statusBarsPadding(),
        ) {
            FiltrosMapa(estado, viewModel)
            estado.guardadaEn?.let { guardadaEn ->
                AvisoSinConexion(
                    guardadaEn = guardadaEn,
                    onReintentar = viewModel::cargar,
                    reintentando = estado.cargando,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }

        if (!estado.verComoLista) {
            FloatingActionButton(
                onClick = ::alTocarMiUbicacion,
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp).padding(bottom = 24.dp),
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.secondary,
            ) {
                Icon(Icons.Rounded.MyLocation, contentDescription = stringResource(R.string.mapa_mi_ubicacion))
            }
        }

        SnackbarHost(avisos, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 8.dp))
    }

    estado.seleccionado?.let { seleccionado ->
        ModalBottomSheet(
            onDismissRequest = { viewModel.seleccionar(null) },
            sheetState = rememberModalBottomSheetState(),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            ResumenIncidente(seleccionado, estado.portadas.urlDe(seleccionado)) {
                viewModel.seleccionar(null)
                onAbrirIncidente(seleccionado.id)
            }
        }
    }
}

@Composable
private fun FiltrosMapa(estado: MapaUiState, viewModel: MapaViewModel) {
    Surface(color = MaterialTheme.colorScheme.background.copy(alpha = 0.94f), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(FAMILIAS_FILTRABLES) { familia ->
                    ChipFiltro(
                        texto = etiquetaFamilia(familia),
                        seleccionado = familia in estado.filtro.familias,
                        onClick = { viewModel.alternarFamilia(familia) },
                        icono = familia.glifo(),
                    )
                }
                items(estado.categorias, key = { it.serviceCode }) { categoria ->
                    ChipFiltro(
                        texto = categoria.nombre,
                        seleccionado = categoria.serviceCode in estado.filtro.categorias,
                        onClick = { viewModel.alternarCategoria(categoria.serviceCode) },
                        icono = categoria.icono(),
                    )
                }
                if (estado.filtro.activo) {
                    item {
                        ChipFiltro(
                            texto = stringResource(R.string.mapa_quitar_filtros),
                            seleccionado = false,
                            onClick = viewModel::limpiarFiltros,
                            icono = Icons.Rounded.FilterAltOff,
                        )
                    }
                }
            }
            Row(Modifier.padding(horizontal = 16.dp)) {
                // Alternativa accesible al mapa: los mismos incidentes como lista, que TalkBack sí recorre.
                FilledTonalButton(onClick = viewModel::alternarLista, shape = MaterialTheme.shapes.small) {
                    Icon(
                        if (estado.verComoLista) Icons.Rounded.Map else Icons.Rounded.FormatListBulleted,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        stringResource(if (estado.verComoLista) R.string.mapa_ver_mapa else R.string.mapa_ver_lista),
                        modifier = Modifier.padding(start = 8.dp),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
fun etiquetaFamilia(familia: Familia): String = stringResource(
    when (familia) {
        Familia.ABIERTO -> R.string.familia_abierto
        Familia.EN_ATENCION -> R.string.familia_en_atencion
        Familia.RESUELTO -> R.string.familia_resuelto
        Familia.RECHAZADO -> R.string.familia_rechazado
    },
)

@Composable
private fun ListaDelMapa(
    incidentes: List<Incidente>,
    portadas: Map<String, String>,
    onAbrir: (String) -> Unit,
    onQuitarFiltros: () -> Unit,
    margenSuperior: Dp,
) {
    if (incidentes.isEmpty()) {
        EstadoVacio(
            icono = Icons.Rounded.FilterAltOff,
            titulo = stringResource(R.string.mapa_sin_resultados_titulo),
            accion = stringResource(R.string.mapa_quitar_filtros),
            onAccion = onQuitarFiltros,
        )
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = margenSuperior, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(incidentes, key = { it.id }) { incidente ->
            TarjetaIncidente(incidente, onClick = { onAbrir(incidente.id) }, urlPortada = portadas.urlDe(incidente))
        }
    }
}

@Composable
private fun ResumenIncidente(incidente: Incidente, urlPortada: String?, onVerDetalle: () -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MiniaturaIncidente(incidente.categoria, incidente.fotoPortada, urlPortada)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SenalEstado(incidente.estado)
                Text(incidente.titulo, style = MaterialTheme.typography.titleLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
        Text(
            stringResource(R.string.tarjeta_meta_corta, incidente.categoria.nombre, textoDias(incidente.diasAbierto)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        BotonPrincipal(stringResource(R.string.mapa_ver_detalle), onVerDetalle)
    }
}

/** El mapa con los marcadores. Tocar un marcador abre el resumen; tocar un grupo acerca el mapa. */
@Composable
fun MapaIncidentes(
    incidentes: List<Incidente>,
    miUbicacion: Coordenada?,
    centrar: Centrado?,
    onIncidenteTocado: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colores = CivikaTheme.colores
    val densidad = LocalDensity.current
    val camara = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(ZonaPiloto.centro.aLatLng(), 15f)
    }
    val cache = rememberCacheMarcadores(colores, densidad)
    val alcance = rememberCoroutineScope()

    MapaBase(
        centro = ZonaPiloto.centro,
        zoom = 15f,
        modifier = modifier,
        descripcion = stringResource(R.string.mapa_descripcion),
        camara = camara,
    ) {
        CapaIncidentes(
            incidentes = incidentes,
            cache = cache,
            onIncidenteTocado = onIncidenteTocado,
            onGrupoTocado = { punto ->
                alcance.launch { camara.animate(CameraUpdateFactory.newLatLngZoom(punto, camara.position.zoom + 2f)) }
            },
        )
        miUbicacion?.let { MarcadorYo(it, cache) }
    }
    LaunchedEffect(centrar) {
        centrar?.let { camara.animate(CameraUpdateFactory.newLatLngZoom(it.punto.aLatLng(), 16f)) }
    }
}
