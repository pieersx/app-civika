package pe.civika.app.feature.mapa

import android.content.Context
import android.view.MotionEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.google.android.gms.maps.GoogleMapOptions
import com.google.android.gms.maps.MapView
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.maps.android.compose.CameraPositionState
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.GoogleMapComposable
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.rememberCameraPositionState
import pe.civika.app.BuildConfig
import pe.civika.app.R
import pe.civika.app.ui.theme.CivikaTheme
import pe.civika.shared.domain.Coordenada

fun Coordenada.aLatLng() = LatLng(latitud, longitud)

/** La zona piloto es un campus: no hace falta alejarse hasta ver la ciudad entera ni acercarse más que a una cuadra. */
private const val ZOOM_MINIMO = 10f
private const val ZOOM_MAXIMO = 20f

/**
 * Google Maps (ADR-22) dentro de Compose. Sigue el tema de la app (JSON oscuro en `res/raw/mapa_oscuro.json`), apaga
 * la rotación, la inclinación y los controles propios (la app trae su botón «mi ubicación») y deja los gestos de
 * desplazar y acercar según [gestos]. El contenido (marcadores, grupos) se pasa en [contenido].
 *
 * Sin clave de Google Maps no se crea el mapa: se muestra [MapaNoDisponible] y la app no se cae.
 */
@Composable
fun MapaBase(
    centro: Coordenada,
    zoom: Float,
    modifier: Modifier = Modifier,
    gestos: Boolean = true,
    descripcion: String? = null,
    camara: CameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(centro.aLatLng(), zoom)
    },
    contenido: @Composable @GoogleMapComposable () -> Unit = {},
) {
    if (!BuildConfig.MAPS_API_KEY_CONFIGURADA) {
        MapaNoDisponible(modifier, descripcion)
        return
    }
    val contexto = LocalContext.current
    val oscuro = CivikaTheme.colores.esOscuro
    val propiedades = remember(oscuro) {
        MapProperties(
            mapStyleOptions = if (oscuro) MapStyleOptions.loadRawResourceStyle(contexto, R.raw.mapa_oscuro) else null,
            minZoomPreference = ZOOM_MINIMO,
            maxZoomPreference = ZOOM_MAXIMO,
        )
    }
    val ajustes = remember(gestos) {
        MapUiSettings(
            compassEnabled = false,
            indoorLevelPickerEnabled = false,
            mapToolbarEnabled = false,
            myLocationButtonEnabled = false,
            rotationGesturesEnabled = false,
            tiltGesturesEnabled = false,
            zoomControlsEnabled = false,
            scrollGesturesEnabled = gestos,
            zoomGesturesEnabled = gestos,
        )
    }
    GoogleMap(
        modifier = modifier,
        cameraPositionState = camara,
        contentDescription = descripcion,
        properties = propiedades,
        uiSettings = ajustes,
        // El tema oscuro va por el JSON de estilo; el esquema de color de Google solo aplica a mapas con Map ID.
        mapColorScheme = null,
        // Con gestos, el mapa se queda con el arrastre y el pellizco aunque esté dentro de algo desplazable (el paso 2
        // del reporte). Sin gestos (el mapa fijo del detalle), el toque sigue desplazando la pantalla.
        mapViewFactory = { contexto, opciones ->
            if (gestos) MapViewQueRetieneGestos(contexto, opciones) else MapView(contexto, opciones)
        },
        content = contenido,
    )
}

/**
 * Un `MapView` que, al empezar a tocarse, pide a sus contenedores que no le quiten el gesto
 * (`requestDisallowInterceptTouchEvent`), como se hace con un mapa dentro de un `ScrollView`. Compose lo respeta en la
 * interoperabilidad: el `AndroidView` del mapa recibe los toques antes que el `verticalScroll` que lo contiene, así que
 * ese desplazamiento no arranca ni con un gesto rápido. Al levantar el dedo, el pedido se olvida solo.
 */
internal class MapViewQueRetieneGestos(contexto: Context, opciones: GoogleMapOptions) : MapView(contexto, opciones) {
    override fun dispatchTouchEvent(evento: MotionEvent): Boolean {
        if (evento.actionMasked == MotionEvent.ACTION_DOWN) parent?.requestDisallowInterceptTouchEvent(true)
        return super.dispatchTouchEvent(evento)
    }
}

/**
 * Para un mapa dentro de contenido desplazable: pone [tocando] en `true` mientras haya algún dedo sobre el mapa, para
 * que el contenedor apague su desplazamiento (`verticalScroll(…, enabled = !tocando)`) y no le robe el arrastre con un
 * dedo ni el pellizco con dos. Mira los toques en el pase inicial, de padre a hijo, sin consumirlos: el mapa los recibe
 * igual. El resto del contenido, fuera del mapa, se sigue desplazando.
 *
 * El apagado llega en el cuadro siguiente al toque; lo inmediato lo pone [MapViewQueRetieneGestos]. Esto cubre además
 * toda la caja del mapa (también el aviso que lo reemplaza si la app se compiló sin clave).
 */
fun Modifier.avisarMientrasSeToca(tocando: MutableState<Boolean>): Modifier = pointerInput(tocando) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        tocando.value = true
        try {
            do {
                val evento = awaitPointerEvent(PointerEventPass.Initial)
            } while (evento.changes.any { it.pressed })
        } finally {
            // También si el gesto se cancela (la pantalla se va): el contenedor no puede quedar sin desplazarse.
            tocando.value = false
        }
    }
}

/** Aviso que reemplaza al mapa cuando la app se compiló sin clave de Google Maps. */
@Composable
fun MapaNoDisponible(modifier: Modifier = Modifier, descripcion: String? = null) {
    Column(
        modifier
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .semantics { if (descripcion != null) contentDescription = descripcion }
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        Icon(
            Icons.Rounded.Map,
            contentDescription = null,
            modifier = Modifier.size(32.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            stringResource(R.string.mapa_no_disponible),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(R.string.mapa_no_disponible_ayuda),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
