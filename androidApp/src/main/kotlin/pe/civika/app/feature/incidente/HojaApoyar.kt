package pe.civika.app.feature.incidente

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import pe.civika.app.R
import pe.civika.app.ui.components.BotonPrincipal
import pe.civika.app.ui.components.BotonSecundario
import pe.civika.app.ui.components.bordeDiscontinuo
import pe.civika.app.ui.components.encabezado
import pe.civika.app.ui.components.mensaje
import pe.civika.app.ui.theme.CivikaTheme
import pe.civika.shared.domain.Validaciones
import java.io.File

/**
 * La hoja «Apoyar» del detalle (ADR-26: un solo «Apoyar», con foto opcional). «Apoyar» es la acción principal; «Añadir
 * foto (opcional)» deja tomar o elegir hasta 3 fotos, que salen con el apoyo por la cola. La cámara ocupa toda la
 * pantalla: la hoja se cierra con [onTomarFoto] y el detalle la vuelve a abrir al volver.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HojaApoyar(
    viewModel: ApoyarConFotosViewModel,
    onCerrar: () -> Unit,
    onTomarFoto: () -> Unit,
    /** El apoyo quedó hecho (sin fotos) o en la cola (con fotos). */
    onApoyado: (conFotos: Boolean) -> Unit,
    onIniciarSesion: () -> Unit,
) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    // Con fotos ya elegidas, las opciones para sumar otra siguen a la vista.
    var anadiendo by rememberSaveable { mutableStateOf(false) }
    val selector = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(Validaciones.MAX_FOTOS)) { uris: List<Uri> ->
        viewModel.agregarFotos(uris.map { it.toString() })
    }
    // Mientras se envía no se cierra (ni deslizando ni con «atrás»): el resultado lo recibe esta hoja.
    val hoja = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { valor -> valor != SheetValue.Hidden || !viewModel.estado.value.enviando },
    )

    LaunchedEffect(estado.listo) { if (estado.listo) onApoyado(estado.conFotos) }
    LaunchedEffect(viewModel) { viewModel.requiereSesion.collect { onIniciarSesion() } }

    ModalBottomSheet(
        onDismissRequest = {
            if (!viewModel.estado.value.enviando) {
                // Cerrar sin apoyar borra las fotos guardadas.
                viewModel.descartar()
                onCerrar()
            }
        },
        sheetState = hoja,
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.apoyar_titulo), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.encabezado())
            if (anadiendo || estado.fotos.isNotEmpty()) {
                Ranuras(estado.fotos, estado.procesandoFoto, quitables = !estado.enviando && !estado.listo, onQuitar = viewModel::quitarFoto)
                if (estado.errorFoto) {
                    Text(stringResource(R.string.foto_error), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                }
                BotonSecundario(
                    stringResource(R.string.foto_tomar),
                    onTomarFoto,
                    habilitado = estado.puedeAgregarFotos,
                    icono = Icons.Rounded.AddAPhoto,
                )
                BotonSecundario(
                    stringResource(R.string.foto_galeria),
                    { selector.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    habilitado = estado.puedeAgregarFotos,
                    icono = Icons.Rounded.PhotoLibrary,
                )
                Text(
                    stringResource(R.string.apoyar_privacidad),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                BotonSecundario(
                    stringResource(R.string.apoyar_anadir_foto),
                    { anadiendo = true },
                    habilitado = !estado.enviando,
                    icono = Icons.Rounded.AddAPhoto,
                )
            }
            estado.error?.let {
                Text(it.mensaje(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
            BotonPrincipal(
                stringResource(R.string.detalle_apoyar),
                viewModel::apoyar,
                cargando = estado.enviando,
                habilitado = !estado.procesandoFoto,
                icono = Icons.Rounded.ThumbUp,
            )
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
                else -> Box(modificador.bordeDiscontinuo(CivikaTheme.colores.bordeCampo), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
