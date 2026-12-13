package pe.civika.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import pe.civika.shared.domain.Categoria
import pe.civika.shared.domain.Incidente

/** Lado de la miniatura de las tarjetas: el mismo en Inicio, el mapa en lista y «Mis reportes» (ADR-26). */
val LADO_MINIATURA = 72.dp

/** Etiquetas para las pruebas: qué muestra la miniatura (la foto ya cargada, el recuadro mientras carga o el ícono). */
const val TAG_MINIATURA_FOTO = "miniatura_foto"
const val TAG_MINIATURA_CARGANDO = "miniatura_cargando"

fun tagMiniaturaCategoria(serviceCode: String) = "miniatura_categoria_$serviceCode"

/** La URL firmada de la portada del [incidente], si ya llegó; `null` si no tiene foto o todavía no se firmó. */
fun Map<String, String>.urlDe(incidente: Incidente): String? = incidente.fotoPortada?.let(::get)

/**
 * Miniatura de una tarjeta: la foto de portada recortada al cuadrado. Mientras carga, el recuadro vacío; si el incidente
 * no tiene foto o falla la descarga, el ícono de su categoría en grande. Es decorativa: la tarjeta ya se describe
 * entera para TalkBack, así que no tiene descripción propia.
 *
 * Coil guarda la imagen por [ruta], no por [url]: la URL firmada cambia cada vez que se vuelve a firmar, y con ella
 * como clave la foto se descargaría de nuevo y parpadearía. Una ruta nunca se reutiliza para otra foto.
 */
@Composable
fun MiniaturaIncidente(categoria: Categoria, ruta: String?, url: String?, modifier: Modifier = Modifier) {
    var fallo by remember(url) { mutableStateOf(false) }
    var cargada by remember(url) { mutableStateOf(false) }
    Box(
        modifier
            .size(LADO_MINIATURA)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        if (url == null || fallo) {
            Icon(
                categoria.icono(),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(36.dp).testTag(tagMiniaturaCategoria(categoria.serviceCode)),
            )
        } else {
            val contexto = LocalPlatformContext.current
            val pedido = remember(url, ruta) {
                ImageRequest.Builder(contexto).data(url).apply {
                    ruta?.let { memoryCacheKey(it).diskCacheKey(it) }
                }.build()
            }
            AsyncImage(
                model = pedido,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onState = { estado ->
                    fallo = estado is AsyncImagePainter.State.Error
                    cargada = estado is AsyncImagePainter.State.Success
                },
                modifier = Modifier.fillMaxSize().testTag(if (cargada) TAG_MINIATURA_FOTO else TAG_MINIATURA_CARGANDO),
            )
        }
    }
}
