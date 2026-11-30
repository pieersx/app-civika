package pe.civika.shared.domain

import kotlin.time.Instant

/**
 * «Tu reporte en curso» de Inicio: el incidente propio más reciente que todavía hay que atender. Los apoyos no
 * cuentan (no son reportes del ciudadano) ni los cerrados (ya no están «en curso»).
 */
fun reporteEnCurso(mios: List<MiIncidente>): Incidente? =
    mios
        .filter { it.relacion == Relacion.AUTOR && it.incidente.estado.familia in FAMILIAS_POR_ATENDER }
        .maxByOrNull { it.desde ?: it.incidente.creadoEn ?: Instant.DISTANT_PAST }
        ?.incidente

/** Un incidente de «Cerca de ti» con su distancia en metros; `null` si el incidente no tiene coordenadas. */
data class IncidenteCercano(val incidente: Incidente, val distanciaM: Double?)

/**
 * «Cerca de ti»: los incidentes por atender, del más próximo a [desde] al más lejano (los que no tienen ubicación
 * al final), solo los de [categoriaId] si se elige una.
 */
fun cercaDeTi(incidentes: List<Incidente>, desde: Coordenada, categoriaId: Int? = null): List<IncidenteCercano> =
    masCercanos(incidentes.filter { categoriaId == null || it.categoria.id == categoriaId }, desde.latitud, desde.longitud)
        .map { incidente ->
            val lat = incidente.latitud
            val lon = incidente.longitud
            IncidenteCercano(incidente, if (lat == null || lon == null) null else distanciaMetros(desde.latitud, desde.longitud, lat, lon))
        }
