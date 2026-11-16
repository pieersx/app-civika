package pe.civika.app.feature.mapa

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Density
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MarkerOptions
import com.google.maps.android.clustering.Cluster
import com.google.maps.android.clustering.ClusterItem
import com.google.maps.android.clustering.ClusterManager
import com.google.maps.android.clustering.view.DefaultClusterRenderer
import com.google.maps.android.compose.GoogleMapComposable
import com.google.maps.android.compose.MapEffect
import com.google.maps.android.compose.MapsComposeExperimentalApi
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.clustering.Clustering
import com.google.maps.android.compose.clustering.rememberClusterManager
import com.google.maps.android.compose.rememberUpdatedMarkerState
import pe.civika.app.ui.theme.CivikaColores
import pe.civika.shared.domain.Coordenada
import pe.civika.shared.domain.Familia
import pe.civika.shared.domain.Incidente

private val CENTRO = Offset(0.5f, 0.5f)

/** Un incidente con ubicación, listo para agruparse en el mapa. */
class ItemIncidente(
    val id: String,
    override val position: LatLng,
    val familia: Familia,
    val categoria: String,
) : ClusterItem {
    override val title: String? = null
    override val snippet: String? = null
    override val zIndex: Float? = null
}

fun Incidente.comoItem(): ItemIncidente? {
    val lat = latitud ?: return null
    val lon = longitud ?: return null
    return ItemIncidente(id, LatLng(lat, lon), estado.familia, categoriaDeMarcador(categoria.serviceCode))
}

/**
 * Los `BitmapDescriptor` de los marcadores, dibujados una sola vez por combinación (familia, categoría), por tamaño
 * de grupo y para el punto «yo». Se crea con el tema y la densidad vigentes; si cambian, se crea otro. Solo se usa
 * dentro del mapa, cuando el SDK de Maps ya está inicializado.
 */
class CacheMarcadores(private val colores: CivikaColores, private val densidad: Density) {
    private val marcadores = HashMap<Pair<Familia, String>, BitmapDescriptor>()
    private val grupos = HashMap<Int, BitmapDescriptor>()
    private val yo: BitmapDescriptor by lazy { BitmapDescriptorFactory.fromBitmap(crearPuntoYo(colores, densidad)) }

    fun marcador(familia: Familia, categoria: String): BitmapDescriptor =
        marcadores.getOrPut(familia to categoria) {
            BitmapDescriptorFactory.fromBitmap(crearMarcador(familia, categoria, colores, densidad))
        }

    fun grupo(cantidad: Int): BitmapDescriptor =
        grupos.getOrPut(cantidad) { BitmapDescriptorFactory.fromBitmap(crearGrupo(cantidad, colores, densidad)) }

    fun yo(): BitmapDescriptor = yo
}

@Composable
fun rememberCacheMarcadores(colores: CivikaColores, densidad: Density): CacheMarcadores =
    remember(colores, densidad) { CacheMarcadores(colores, densidad) }

/** Dibuja el marcador de cada incidente y los grupos con su conteo. */
private class RenderizadorIncidentes(
    contexto: Context,
    mapa: GoogleMap,
    manager: ClusterManager<ItemIncidente>,
    private val cache: CacheMarcadores,
) : DefaultClusterRenderer<ItemIncidente>(contexto, mapa, manager) {

    // Se agrupan desde 2 puntos cercanos (el valor por defecto de la biblioteca es 4).
    override fun shouldRenderAsCluster(cluster: Cluster<ItemIncidente>): Boolean = cluster.size >= 2

    override fun onBeforeClusterItemRendered(item: ItemIncidente, markerOptions: MarkerOptions) {
        markerOptions.icon(cache.marcador(item.familia, item.categoria)).anchor(CENTRO.x, CENTRO.y)
    }

    override fun onBeforeClusterRendered(cluster: Cluster<ItemIncidente>, markerOptions: MarkerOptions) {
        markerOptions.icon(cache.grupo(cluster.size)).anchor(CENTRO.x, CENTRO.y)
    }
}

/**
 * Incidentes agrupados con `Clustering` de maps-compose-utils. Con cientos de puntos (500 en la prueba de carga) se
 * agrupan hasta acercarse bastante. Tocar un marcador avisa con [onIncidenteTocado]; tocar un grupo, con [onGrupoTocado].
 */
@OptIn(MapsComposeExperimentalApi::class)
@Composable
@GoogleMapComposable
fun CapaIncidentes(
    incidentes: List<Incidente>,
    cache: CacheMarcadores,
    onIncidenteTocado: (String) -> Unit,
    onGrupoTocado: (LatLng) -> Unit,
) {
    val contexto = LocalContext.current
    val items = remember(incidentes) { incidentes.mapNotNull { it.comoItem() } }
    val alTocarIncidente = rememberUpdatedState(onIncidenteTocado)
    val alTocarGrupo = rememberUpdatedState(onGrupoTocado)
    val manager = rememberClusterManager<ItemIncidente>()

    // Un renderizador nuevo cuando cambia el cache (tema o densidad distintos).
    MapEffect(manager, cache) { mapa ->
        manager?.renderer = RenderizadorIncidentes(contexto, mapa, manager, cache)
    }
    SideEffect {
        manager?.setOnClusterItemClickListener { item ->
            alTocarIncidente.value(item.id)
            true
        }
        manager?.setOnClusterClickListener { grupo ->
            alTocarGrupo.value(grupo.position)
            true
        }
    }
    if (manager != null) Clustering(items = items, clusterManager = manager)
}

/** Un solo marcador, sin agrupar (mapa pequeño del detalle). */
@Composable
@GoogleMapComposable
fun MarcadorIncidente(incidente: Incidente, cache: CacheMarcadores) {
    val item = incidente.comoItem() ?: return
    Marker(
        state = rememberUpdatedMarkerState(item.position),
        icon = cache.marcador(item.familia, item.categoria),
        anchor = CENTRO,
    )
}

/** El punto de «mi ubicación». */
@Composable
@GoogleMapComposable
fun MarcadorYo(ubicacion: Coordenada, cache: CacheMarcadores) {
    Marker(
        state = rememberUpdatedMarkerState(ubicacion.aLatLng()),
        icon = cache.yo(),
        anchor = CENTRO,
        zIndex = 2f,
    )
}
