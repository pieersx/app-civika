package pe.civika.shared.domain

/**
 * Indicador público de una Zona (RF-14, ADR-23): las cifras que ve moderación en el panel para los incidentes de los
 * últimos 90 días. [cifras] es `null` cuando la Zona tiene menos de 5 incidentes: el servidor no las publica.
 */
data class IndicadorPublico(val zona: String, val cifras: CifrasZona?) {
    val datosInsuficientes: Boolean get() = cifras == null
}

/**
 * [recibidos] incluye los rechazados, como el panel. [tiempoPromedioDias] y [pctDentroPlazo] son `null` si todavía no
 * hay incidentes resueltos.
 */
data class CifrasZona(
    val recibidos: Int,
    val resueltos: Int,
    val tiempoPromedioDias: Double?,
    val pctDentroPlazo: Double?,
)
