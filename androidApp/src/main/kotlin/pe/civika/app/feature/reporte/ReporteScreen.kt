package pe.civika.app.feature.reporte

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.rememberCameraPositionState
import kotlinx.coroutines.flow.filter
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import pe.civika.app.R
import pe.civika.app.device.AjustesApp
import pe.civika.app.feature.mapa.MapaBase
import pe.civika.app.feature.mapa.avisarMientrasSeToca
import pe.civika.app.feature.mapa.aLatLng
import pe.civika.app.ui.components.BarraSuperior
import pe.civika.app.ui.components.BotonAvisoPiloto
import pe.civika.app.ui.components.BotonPrincipal
import pe.civika.app.ui.components.BotonSecundario
import pe.civika.app.ui.components.CampoTexto
import pe.civika.app.ui.components.CampoUi
import pe.civika.app.ui.components.CargandoEsqueleto
import pe.civika.app.ui.components.ChipFiltro
import pe.civika.app.ui.components.CivikaTextButton
import pe.civika.app.ui.components.encabezado
import pe.civika.app.ui.components.icono
import pe.civika.app.ui.components.mensaje
import pe.civika.app.ui.components.mensajeDeCampo
import pe.civika.app.ui.components.textoDias
import pe.civika.app.ui.theme.CivikaTheme
import pe.civika.shared.domain.Categoria
import pe.civika.shared.domain.Familia
import pe.civika.shared.domain.PosibleDuplicado
import pe.civika.shared.domain.Validaciones
import java.io.File
import kotlin.math.roundToInt

/**
 * Reportar en 3 pasos (ADR-26). No tiene pantalla de confirmación: al llegar el reporte se abre su detalle con
 * [onEnviado] (y un aviso con el código y quién lo atiende); si queda en la cola, «Mis reportes» con [onGuardado].
 */
@Composable
fun ReporteScreen(
    onCerrar: () -> Unit,
    /**
     * El incidente creado o apoyado y el aviso que se muestra al abrir su detalle. Con [pedirNotificaciones], quien
     * navega pide el permiso de notificaciones cuando el aviso termina: si el diálogo del sistema se abriera a la vez,
     * taparía la confirmación del envío.
     */
    onEnviado: (incidenteId: String, aviso: String, pedirNotificaciones: Boolean) -> Unit,
    /** Quedó en la cola (sin señal o con error): se abre «Mis reportes» con este aviso. */
    onGuardado: (aviso: String) -> Unit,
    /** El widget pidió reportar con este reporte ya abierto: se vuelve al paso de la foto y se avisa con [onVueltoAFoto]. */
    volverAFoto: Boolean = false,
    onVueltoAFoto: () -> Unit = {},
    viewModel: ReporteViewModel = koinViewModel(),
    ajustes: AjustesApp = koinInject(),
) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    val contexto = LocalContext.current
    val recursos = LocalResources.current
    var camara by rememberSaveable { mutableStateOf(false) }
    var confirmarSalida by remember { mutableStateOf(false) }
    val notificacionesPreguntadas by ajustes.notificacionesPreguntadas.collectAsStateWithLifecycle(initialValue = true)

    LaunchedEffect(volverAFoto) {
        if (volverAFoto) {
            // Ni la cámara ni el «¿Salir?» de antes quedan encima del paso de la foto.
            camara = false
            confirmarSalida = false
            viewModel.volverAlPasoFoto()
            onVueltoAFoto()
        }
    }

    // Terminó el envío: se navega una sola vez, con el aviso ya escrito.
    LaunchedEffect(estado.salida) {
        when (val salida = estado.salida) {
            null -> return@LaunchedEffect
            is SalidaReporte.Detalle -> {
                val aviso = when {
                    salida.apoyo -> recursos.getString(R.string.aviso_apoyo_agregado)
                    salida.entidad == null -> recursos.getString(R.string.reporte_aviso_enviado_moderacion, salida.codigo)
                    else -> recursos.getString(R.string.reporte_aviso_enviado, salida.codigo, nombreCortoDe(salida.entidad, estado.atencion))
                }
                // Tras el primer envío que llega se pide el permiso de notificaciones (Android 13+), con el diálogo del
                // sistema. Lo pide la navegación cuando termina el aviso, y lo marca como preguntado al pedirlo.
                val pedir = !notificacionesPreguntadas && faltaPermisoDeNotificaciones(contexto)
                viewModel.salidaAtendida()
                onEnviado(salida.incidenteId, aviso, pedir)
            }
            is SalidaReporte.MisReportes -> {
                viewModel.salidaAtendida()
                onGuardado(recursos.getString(if (salida.conError) R.string.reporte_aviso_error else R.string.reporte_aviso_guardado))
            }
        }
    }

    fun salir() {
        when {
            estado.encolado -> onCerrar()
            viewModel.hayBorrador() -> confirmarSalida = true
            else -> {
                viewModel.descartarBorrador()
                onCerrar()
            }
        }
    }

    BackHandler(enabled = camara) { camara = false }
    BackHandler(enabled = !camara) { if (!viewModel.atras()) salir() }

    if (camara) {
        CamaraCaptura(
            onFoto = {
                viewModel.agregarFoto(it)
                camara = false
            },
            onCerrar = { camara = false },
        )
        return
    }

    Scaffold(
        topBar = { BarraSuperior(stringResource(R.string.reporte_titulo), onVolver = { if (!viewModel.atras()) salir() }) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { relleno ->
        Column(Modifier.fillMaxSize().padding(relleno)) {
            Progreso(estado)
            Box(Modifier.weight(1f)) {
                when (estado.paso) {
                    PasoReporte.FOTO -> PasoFoto(estado, viewModel, onTomarFoto = { camara = true })
                    PasoReporte.LUGAR -> PasoLugar(estado, viewModel)
                    PasoReporte.REVISAR -> PasoRevisar(estado, viewModel)
                }
            }
        }
    }

    if (confirmarSalida) {
        AlertDialog(
            onDismissRequest = { confirmarSalida = false },
            title = { Text(stringResource(R.string.reporte_salir_titulo)) },
            text = { Text(stringResource(R.string.reporte_salir_texto)) },
            confirmButton = {
                CivikaTextButton(stringResource(R.string.reporte_salir_confirmar), {
                    confirmarSalida = false
                    viewModel.descartarBorrador()
                    onCerrar()
                })
            },
            dismissButton = { CivikaTextButton(stringResource(R.string.reporte_salir_seguir), { confirmarSalida = false }) },
        )
    }
}

/** El nombre corto de la entidad si es la que se mostró antes de enviar; si el servidor derivó a otra, la suya. */
private fun nombreCortoDe(entidad: String, atencion: Atencion): String =
    (atencion as? Atencion.Entidad)?.entidad?.takeIf { it.nombre == entidad }?.nombreCorto ?: entidad

private fun faltaPermisoDeNotificaciones(contexto: android.content.Context): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(contexto, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

@Composable
private fun nombreDelPaso(paso: PasoReporte): String = stringResource(
    when (paso) {
        PasoReporte.FOTO -> R.string.paso_foto
        PasoReporte.LUGAR -> R.string.paso_lugar
        PasoReporte.REVISAR -> R.string.paso_revisar
    },
)

@Composable
private fun Progreso(estado: ReporteUiState) {
    val texto = stringResource(R.string.reporte_paso_de, estado.paso.ordinal + 1, PasoReporte.entries.size, nombreDelPaso(estado.paso))
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(texto, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.encabezado())
        LinearProgressIndicator(
            progress = { estado.progreso },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).semantics { contentDescription = texto },
            color = MaterialTheme.colorScheme.secondary,
            trackColor = MaterialTheme.colorScheme.outlineVariant,
        )
    }
}

/**
 * Cuerpo desplazable con el botón de acción fijo abajo. Con [desplazable] en `false` (mientras se arrastra un mapa del
 * contenido) el cuerpo deja de desplazarse sin perder dónde estaba.
 */
@Composable
private fun PasoMarco(accion: @Composable () -> Unit, desplazable: Boolean = true, contenido: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().imePadding()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState(), enabled = desplazable).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) { contenido() }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            accion()
        }
    }
}

// ---------------------------------------------------------------- Paso 1: foto y categoría

@Composable
private fun PasoFoto(estado: ReporteUiState, viewModel: ReporteViewModel, onTomarFoto: () -> Unit) {
    val restantes = Validaciones.MAX_FOTOS - estado.fotos.size
    val selector = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(Validaciones.MAX_FOTOS)) { uris: List<Uri> ->
        uris.take(restantes).forEach { viewModel.agregarFoto(it.toString()) }
    }
    PasoMarco(
        accion = {
            BotonPrincipal(
                stringResource(
                    when {
                        estado.fotos.isEmpty() -> R.string.foto_continuar_deshabilitado
                        estado.categoria == null -> R.string.categoria_elegir
                        else -> R.string.continuar
                    },
                ),
                viewModel::siguiente,
                habilitado = estado.puedeContinuar,
            )
            Text(
                stringResource(R.string.reporte_emergencias),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.foto_titulo), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.encabezado())
            Text(
                stringResource(R.string.foto_texto, Validaciones.MAX_FOTOS),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (estado.fotos.isNotEmpty() || estado.procesandoFoto) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                estado.fotos.forEachIndexed { indice, ruta ->
                    MiniaturaFoto(ruta, indice + 1, onQuitar = { viewModel.quitarFoto(ruta) }, modifier = Modifier.weight(1f))
                }
                if (estado.procesandoFoto) {
                    Box(
                        Modifier.weight(1f).aspectRatio(1f).clip(MaterialTheme.shapes.medium).semantics { contentDescription = "" },
                        contentAlignment = Alignment.Center,
                    ) { CircularProgressIndicator() }
                }
                repeat((restantes - if (estado.procesandoFoto) 1 else 0).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (estado.errorFoto) {
            Text(stringResource(R.string.foto_error), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BotonSecundario(
                texto = stringResource(R.string.foto_tomar),
                onClick = onTomarFoto,
                habilitado = estado.puedeAgregarFotos,
                icono = Icons.Rounded.AddAPhoto,
            )
            BotonSecundario(
                texto = stringResource(R.string.foto_galeria),
                onClick = { selector.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                habilitado = estado.puedeAgregarFotos,
                icono = Icons.Rounded.PhotoLibrary,
            )
        }

        Text(stringResource(R.string.categoria_titulo), style = MaterialTheme.typography.titleLarge, modifier = Modifier.encabezado())
        estado.categoriaSugerida?.let { sugerida ->
            ChipSugerencia(
                nombre = sugerida.nombre,
                confianza = estado.sugerencia?.confianza ?: 0f,
                seleccionada = estado.categoriaId == sugerida.id,
                onClick = viewModel::aceptarSugerencia,
            )
        }
        if (estado.categorias.isEmpty()) {
            CargandoEsqueleto(filas = 2)
        } else {
            GrillaCategorias(estado.categorias, estado.categoriaId, viewModel::cambiarCategoria)
        }
    }
}

@Composable
private fun MiniaturaFoto(ruta: String, numero: Int, onQuitar: () -> Unit, modifier: Modifier) {
    Box(modifier.aspectRatio(1f)) {
        AsyncImage(
            model = File(ruta),
            contentDescription = stringResource(R.string.foto_cd, numero),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().clip(MaterialTheme.shapes.medium),
        )
        IconButton(
            onClick = onQuitar,
            modifier = Modifier.align(Alignment.TopEnd).padding(2.dp),
        ) {
            Icon(
                Icons.Rounded.Close,
                contentDescription = stringResource(R.string.foto_quitar, numero),
                tint = Color.White,
                modifier = Modifier
                    .size(28.dp)
                    // Fondo oscuro: la X blanca debe verse también sobre una foto clara.
                    .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                    .padding(4.dp),
            )
        }
    }
}

/** Las categorías en dos columnas: ícono y nombre, sin párrafos. Una sola se elige (grupo de radio para TalkBack). */
@Composable
private fun GrillaCategorias(categorias: List<Categoria>, elegida: Int?, onElegir: (Int) -> Unit) {
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        categorias.chunked(2).forEach { fila ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                fila.forEach { categoria ->
                    TarjetaCategoria(
                        nombre = categoria.nombre,
                        icono = categoria.icono(),
                        seleccionada = elegida == categoria.id,
                        onElegir = { onElegir(categoria.id) },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
                if (fila.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** Elegida: borde verde de 2 dp, ícono invertido y una marca de verificación (el estado no va solo en el color). */
@Composable
private fun TarjetaCategoria(nombre: String, icono: ImageVector, seleccionada: Boolean, onElegir: () -> Unit, modifier: Modifier) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = if (seleccionada) BorderStroke(2.dp, MaterialTheme.colorScheme.secondary) else BorderStroke(1.dp, CivikaTheme.colores.borde),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .heightIn(min = 96.dp)
                .selectable(selected = seleccionada, role = Role.RadioButton, onClick = onElegir)
                .padding(horizontal = 8.dp, vertical = 12.dp),
        ) {
            Column(
                Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    Modifier
                        .size(44.dp)
                        .background(
                            if (seleccionada) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.background,
                            MaterialTheme.shapes.small,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        icono,
                        contentDescription = null,
                        tint = if (seleccionada) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.secondary,
                    )
                }
                Text(nombre, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
            }
            if (seleccionada) {
                Icon(
                    Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.align(Alignment.TopEnd).size(20.dp),
                )
            }
        }
    }
}

/** La Sugerencia de categoría (ADR-13): un chip con su confianza. Nunca se elige sola; tocarlo la elige. */
@Composable
private fun ChipSugerencia(nombre: String, confianza: Float, seleccionada: Boolean, onClick: () -> Unit) {
    val porcentaje = (confianza * 100).roundToInt()
    val descripcion = stringResource(R.string.sugerencia_cd, nombre, porcentaje)
    ChipFiltro(
        texto = stringResource(R.string.sugerencia_chip, nombre, porcentaje),
        seleccionado = seleccionada,
        onClick = onClick,
        // El ícono cambia además del color: el estado no se comunica solo con color.
        icono = if (seleccionada) Icons.Rounded.Check else Icons.Rounded.AutoAwesome,
        modifier = Modifier.semantics { contentDescription = descripcion },
    )
}

// ---------------------------------------------------------------- Paso 2: lugar y descripción

private fun tienePermisoDeUbicacion(contexto: android.content.Context) =
    listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION).any {
        ContextCompat.checkSelfPermission(contexto, it) == PackageManager.PERMISSION_GRANTED
    }

@Composable
private fun PasoLugar(estado: ReporteUiState, viewModel: ReporteViewModel) {
    val contexto = LocalContext.current
    var usandoGps by remember { mutableStateOf(false) }
    var permisoNegado by remember { mutableStateOf(false) }
    val centro = remember { viewModel.centroInicial() }
    val camara = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(centro.aLatLng(), 17f)
    }
    // Mientras un dedo está sobre el mapa, el paso no se desplaza: si no, el desplazamiento del paso se quedaba con el
    // arrastre y el pellizco, y el mapa apenas se movía.
    val tocandoMapa = remember { mutableStateOf(false) }

    val pedirPermiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { resultado ->
        if (resultado.values.any { it }) {
            usandoGps = true
            viewModel.ubicarme()
        } else {
            permisoNegado = true
        }
    }

    fun usarMiUbicacion() {
        permisoNegado = false
        if (tienePermisoDeUbicacion(contexto)) {
            usandoGps = true
            viewModel.ubicarme()
        } else {
            // El permiso se pide ahora, al tocar el botón, y no al abrir la app.
            pedirPermiso.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }

    // Si ya hay permiso, se intenta ubicar al entrar al paso sin que el ciudadano tenga que pedirlo.
    LaunchedEffect(Unit) {
        if (estado.latitud == null && tienePermisoDeUbicacion(contexto)) {
            usandoGps = true
            viewModel.ubicarme()
        }
    }
    // Cuando llega la posición del GPS, el mapa se mueve hasta ella.
    LaunchedEffect(estado.buscandoUbicacion) {
        if (!estado.buscandoUbicacion && usandoGps && estado.latitud != null && estado.longitud != null) {
            usandoGps = false
            camara.animate(CameraUpdateFactory.newLatLngZoom(LatLng(estado.latitud, estado.longitud), 17f))
        }
    }
    // El centro del mapa es el punto: se actualiza cada vez que el mapa deja de moverse (y una vez al empezar).
    LaunchedEffect(camara) {
        snapshotFlow { camara.isMoving to camara.position.target }
            .filter { (moviendose, _) -> !moviendose }
            .collect { (_, objetivo) -> viewModel.moverPunto(objetivo.latitude, objetivo.longitude) }
    }

    PasoMarco(
        accion = { BotonPrincipal(stringResource(R.string.continuar), viewModel::siguiente, habilitado = estado.puedeContinuar) },
        desplazable = !tocandoMapa.value,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.ubicacion_titulo), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.encabezado())
            Text(stringResource(R.string.ubicacion_texto), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(240.dp)
                .clip(MaterialTheme.shapes.medium)
                .testTag(TAG_MAPA_LUGAR)
                .avisarMientrasSeToca(tocandoMapa),
        ) {
            MapaBase(
                centro = centro,
                zoom = 17f,
                modifier = Modifier.fillMaxSize(),
                descripcion = stringResource(R.string.ubicacion_mapa_cd),
                camara = camara,
            )
            Icon(
                Icons.Rounded.Place,
                contentDescription = stringResource(R.string.ubicacion_pin_cd),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.align(Alignment.Center).offset(y = (-24).dp).size(48.dp),
            )
            BotonMiUbicacion(
                buscando = estado.buscandoUbicacion,
                onClick = ::usarMiUbicacion,
                modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
            )
        }
        Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (estado.fueraDeZona) {
                Aviso(Icons.Rounded.Warning, stringResource(R.string.error_fuera_de_zona), MaterialTheme.colorScheme.error)
            } else if (estado.ubicacionValida) {
                Aviso(Icons.Rounded.CheckCircle, stringResource(R.string.ubicacion_dentro), CivikaTheme.colores.estado(Familia.RESUELTO).texto)
            }
            if (permisoNegado) Aviso(Icons.Rounded.ErrorOutline, stringResource(R.string.mapa_permiso_ubicacion_negado), MaterialTheme.colorScheme.onSurface)
            if (estado.ubicacionNoDisponible) Aviso(Icons.Rounded.ErrorOutline, stringResource(R.string.mapa_ubicacion_no_disponible), MaterialTheme.colorScheme.onSurface)
            if (estado.ubicacionSimulada) Aviso(Icons.Rounded.Warning, stringResource(R.string.ubicacion_simulada), MaterialTheme.colorScheme.onSurface)
        }
        val largo = estado.descripcion.length
        CampoTexto(
            valor = estado.descripcion,
            onCambio = viewModel::cambiarDescripcion,
            etiqueta = stringResource(R.string.descripcion),
            ayuda = stringResource(R.string.descripcion_ayuda),
            // El contador solo aparece cerca del límite.
            contador = if (largo > Validaciones.DESCRIPCION_MAX - AVISO_LIMITE) {
                stringResource(R.string.descripcion_contador, largo, Validaciones.DESCRIPCION_MAX)
            } else {
                null
            },
            ejemplo = stringResource(R.string.descripcion_ejemplo),
            error = if (estado.intentoLugar) estado.validacionDescripcion.mensajeDeCampo(CampoUi.DESCRIPCION) else null,
            minLineas = 3,
        )
    }
}

/** Faltan estos caracteres para el límite de la descripción cuando aparece el contador. */
private const val AVISO_LIMITE = 200

/** «Usar mi ubicación» sobre el mapa, como en cualquier app de mapas: 48 dp y con nombre para TalkBack. */
@Composable
private fun BotonMiUbicacion(buscando: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val descripcion = stringResource(if (buscando) R.string.ubicacion_buscando else R.string.ubicacion_usar_mia)
    Surface(
        onClick = onClick,
        enabled = !buscando,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.secondary,
        shadowElevation = 2.dp,
        modifier = modifier.size(48.dp).semantics { contentDescription = descripcion },
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (buscando) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
            } else {
                Icon(Icons.Rounded.MyLocation, contentDescription = null)
            }
        }
    }
}

@Composable
private fun Aviso(icono: ImageVector, texto: String, color: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
        Icon(icono, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
        Text(texto, style = MaterialTheme.typography.bodyMedium, color = color)
    }
}

// ---------------------------------------------------------------- Paso 3: revisar y enviar

@Composable
private fun PasoRevisar(estado: ReporteUiState, viewModel: ReporteViewModel) {
    PasoMarco(
        accion = {
            BotonPrincipal(
                stringResource(R.string.revisar_enviar),
                viewModel::enviar,
                habilitado = estado.puedeContinuar,
                cargando = estado.enviando,
            )
        },
    ) {
        Text(stringResource(R.string.revisar_titulo), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.encabezado())
        ResumenReporte(estado)
        LineaAtencion(estado.atencion)
        if (estado.duplicados.isNotEmpty()) {
            Text(stringResource(R.string.duplicados_titulo), style = MaterialTheme.typography.titleLarge, modifier = Modifier.encabezado())
            estado.duplicados.take(MAX_DUPLICADOS).forEach { duplicado ->
                TarjetaDuplicado(duplicado, estado.categoria?.nombre, habilitado = !estado.enviando && !estado.encolado, onApoyar = { viewModel.apoyar(duplicado) })
            }
        }
        estado.error?.let { Text(it.mensaje(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
    }
}

/** Más de tres parecidos no ayudan a decidir: se ofrecen los más cercanos. */
private const val MAX_DUPLICADOS = 3

/** Miniatura, categoría con su ícono, lugar y la descripción recortada. */
@Composable
private fun ResumenReporte(estado: ReporteUiState) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, CivikaTheme.colores.borde),
    ) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            estado.fotos.firstOrNull()?.let { primera ->
                AsyncImage(
                    model = File(primera),
                    contentDescription = pluralStringResource(R.plurals.revisar_fotos_cd, estado.fotos.size, estado.fotos.size),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(80.dp).clip(MaterialTheme.shapes.small),
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                estado.categoria?.let { categoria ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(categoria.icono(), contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
                        Text(categoria.nombre, style = MaterialTheme.typography.titleMedium)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.Place, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    Text(stringResource(R.string.revisar_lugar), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(estado.descripcion.trim(), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * «Lo atenderá: X» o «Lo revisará moderación» (ADR-26). Si no se pudo saber, no se muestra nada. Junto al nombre
 * completo de la entidad va la «i» del aviso de piloto (ADR-12).
 */
@Composable
private fun LineaAtencion(atencion: Atencion) {
    val texto = when (atencion) {
        is Atencion.Entidad -> stringResource(R.string.revisar_atendera, atencion.entidad.nombre)
        Atencion.Moderacion -> stringResource(R.string.revisar_moderacion)
        Atencion.Consultando, Atencion.Desconocida -> null
    }
    // Llega después de abrir el paso: TalkBack la anuncia cuando aparece.
    Box(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
        if (texto != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.shapes.medium)
                    .padding(start = 16.dp, end = if (atencion is Atencion.Entidad) 4.dp else 16.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Rounded.Business, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                Text(
                    texto,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (atencion is Atencion.Entidad) {
                    BotonAvisoPiloto(atencion.entidad.nombre, color = MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }
        }
    }
}

@Composable
private fun TarjetaDuplicado(duplicado: PosibleDuplicado, categoria: String?, habilitado: Boolean, onApoyar: () -> Unit) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, CivikaTheme.colores.borde),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(listOfNotNull(duplicado.codigo, categoria).joinToString(" · "), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(
                    R.string.duplicados_meta,
                    duplicado.distanciaM.roundToInt(),
                    pluralStringResource(R.plurals.apoyos_n, duplicado.apoyos, duplicado.apoyos),
                    textoDias(duplicado.diasAbierto),
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val descripcion = stringResource(R.string.duplicados_apoyar_cd, duplicado.codigo)
            BotonSecundario(
                stringResource(R.string.duplicados_apoyar),
                onApoyar,
                modifier = Modifier.semantics { contentDescription = descripcion },
                habilitado = habilitado,
            )
        }
    }
}

/** La caja del mapa del paso «¿Dónde está?», con o sin clave de Google Maps (el mapa real no expone su descripción en las pruebas). */
const val TAG_MAPA_LUGAR = "mapa-lugar"
