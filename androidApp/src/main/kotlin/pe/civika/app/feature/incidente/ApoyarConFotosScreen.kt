package pe.civika.app.feature.incidente

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import pe.civika.app.R
import pe.civika.app.feature.reporte.CamaraCaptura
import pe.civika.app.ui.components.BarraSuperior
import pe.civika.app.ui.components.BotonPrincipal
import pe.civika.app.ui.components.BotonSecundario
import pe.civika.app.ui.components.bordeDiscontinuo
import pe.civika.app.ui.components.encabezado
import pe.civika.app.ui.components.icono
import pe.civika.app.ui.components.mensaje
import pe.civika.app.ui.theme.CivikaTheme
import pe.civika.shared.domain.Incidente
import pe.civika.shared.domain.Validaciones
import java.io.File

/** Tablero `AgregarFotos`: sumar hasta 3 fotos al apoyar un incidente. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApoyarConFotosScreen(
    incidenteId: String,
    onVolver: () -> Unit,
    onIniciarSesion: () -> Unit,
    viewModel: ApoyarConFotosViewModel = koinViewModel(parameters = { parametersOf(incidenteId) }),
) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    var camara by rememberSaveable { mutableStateOf(false) }
    val selector = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(Validaciones.MAX_FOTOS)) { uris: List<Uri> ->
        viewModel.agregarFotos(uris.map { it.toString() })
    }

    // Mientras se envía no se sale: el envío lee las fotos que salir borraría.
    fun salir() {
        if (estado.enviando) return
        viewModel.descartar()
        onVolver()
    }

    LaunchedEffect(estado.listo) { if (estado.listo) onVolver() }
    LaunchedEffect(viewModel) { viewModel.requiereSesion.collect { onIniciarSesion() } }
    BackHandler(enabled = camara) { camara = false }
    BackHandler(enabled = !camara) { salir() }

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
        topBar = { BarraSuperior(stringResource(R.string.apoyar_fotos_barra), onVolver = ::salir) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { relleno ->
        Column(Modifier.fillMaxSize().padding(relleno)) {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.apoyar_fotos_titulo), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.encabezado())
                    Text(
                        stringResource(R.string.apoyar_fotos_texto),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                estado.incidente?.let { IncidenteApoyado(it) }
                Ranuras(estado.fotos, estado.procesandoFoto, quitables = !estado.enviando && !estado.listo, onQuitar = viewModel::quitarFoto)
                Text(
                    if (estado.fotos.isEmpty()) {
                        stringResource(R.string.apoyar_fotos_ninguna)
                    } else {
                        stringResource(R.string.apoyar_fotos_contador, estado.fotos.size, Validaciones.MAX_FOTOS)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                )
                if (estado.errorFoto) {
                    Text(stringResource(R.string.foto_error), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BotonSecundario(
                        stringResource(R.string.foto_tomar),
                        { camara = true },
                        Modifier.weight(1f),
                        habilitado = estado.puedeAgregarFotos,
                        icono = Icons.Rounded.AddAPhoto,
                    )
                    BotonSecundario(
                        stringResource(R.string.apoyar_fotos_galeria),
                        { selector.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        Modifier.weight(1f),
                        habilitado = estado.puedeAgregarFotos,
                        icono = Icons.Rounded.PhotoLibrary,
                    )
                }
                Text(
                    stringResource(R.string.apoyar_fotos_privacidad),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                estado.error?.let {
                    Text(it.mensaje(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                }
            }
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp).navigationBarsPadding()) {
                if (estado.fotos.isEmpty()) {
                    BotonSecundario(stringResource(R.string.apoyar_fotos_sin_fotos), viewModel::apoyar, habilitado = !estado.enviando && !estado.procesandoFoto)
                } else {
                    BotonPrincipal(stringResource(R.string.apoyar_fotos_enviar), viewModel::apoyar, cargando = estado.enviando, habilitado = !estado.procesandoFoto)
                }
            }
        }
    }
}

@Composable
private fun IncidenteApoyado(incidente: Incidente) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, CivikaTheme.colores.borde),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(40.dp).background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.12f), MaterialTheme.shapes.small),
                contentAlignment = Alignment.Center,
            ) {
                Icon(incidente.categoria.icono(), contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
            }
            Column(Modifier.weight(1f)) {
                Text(incidente.titulo, style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.apoyar_fotos_codigo_estado, incidente.codigo, incidente.estado.etiqueta),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Tres ranuras: las fotos elegidas (con «Quitar») y las vacías con borde discontinuo. */
@Composable
private fun Ranuras(fotos: List<String>, procesando: Boolean, quitables: Boolean, onQuitar: (String) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(Validaciones.MAX_FOTOS) { indice ->
            val ruta = fotos.getOrNull(indice)
            val modificador = Modifier.weight(1f).aspectRatio(1f)
            when {
                ruta != null -> Box(modificador) {
                    AsyncImage(
                        model = File(ruta),
                        contentDescription = stringResource(R.string.foto_cd, indice + 1),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().clip(MaterialTheme.shapes.medium),
                    )
                    IconButton(onClick = { onQuitar(ruta) }, enabled = quitables, modifier = Modifier.align(Alignment.TopEnd)) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.foto_quitar, indice + 1),
                            tint = Color.White,
                            // Fondo oscuro: la X blanca debe verse también sobre una foto clara.
                            modifier = Modifier.size(28.dp).background(Color.Black.copy(alpha = 0.6f), CircleShape).padding(4.dp),
                        )
                    }
                }
                indice == fotos.size && procesando -> Box(modificador, contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                else -> Column(
                    modificador.bordeDiscontinuo(CivikaTheme.colores.bordeCampo),
                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(stringResource(R.string.apoyar_fotos_vacia), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
