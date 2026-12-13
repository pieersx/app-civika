package pe.civika.shared.domain

/** Una etiqueta que el clasificador del celular encontró en la foto, con su confianza (0 a 1). */
data class EtiquetaImagen(val texto: String, val confianza: Float)

/** La categoría que se le propone al ciudadano (ADR-13). Él decide: nunca se selecciona sola. */
data class SugerenciaCategoria(val serviceCode: String, val confianza: Float)

/**
 * La Sugerencia de categoría que se registra con el reporte para medir el acierto (ADR-13): el id de la categoría
 * **sugerida** (aunque el ciudadano elija otra) y su confianza. Va completa o no va: no existe una sin la otra, ni con
 * una confianza fuera de 0 a 1 (el constructor lanza). Lo que llega de afuera (columnas, valores sueltos) pasa por
 * [de], que nunca lanza: la sugerencia es un extra y no debe hacer fallar el envío.
 */
data class SugerenciaRegistrada(val categoriaId: Int, val confianza: Float) {
    init {
        require(confianza in 0f..1f) { "La confianza va de 0 a 1 (llegó $confianza)" }
    }

    companion object {
        /** Desde dos valores sueltos (columnas, parámetros): `null` si falta alguno o la confianza no va de 0 a 1. */
        fun de(categoriaId: Int?, confianza: Float?): SugerenciaRegistrada? {
            if (categoriaId == null || confianza == null || confianza !in 0f..1f) return null
            return SugerenciaRegistrada(categoriaId, confianza)
        }
    }
}

/** Por debajo de esta confianza la sugerencia confunde más de lo que ayuda: no se muestra (ADR-13). */
const val CONFIANZA_MINIMA_SUGERENCIA = 0.6f

/**
 * Traduce las etiquetas genéricas del modelo base de ML Kit Image Labeling a los `service_code` del seed. Solo usa
 * etiquetas que existen en ese modelo (su mapa de etiquetas, en inglés): no conoce «bache» ni «rampa», así que se
 * apoya en lo que sí reconoce. Se quedan fuera las demasiado genéricas (`Brick`, `Soil`, `Paper`…), que aparecen en
 * fotos sin ningún problema; la tabla se afina con las fotos del ensayo en el celular.
 *
 * Alumbrado público, agua y desagüe y señalización no tienen mapeo: el modelo base no tiene etiquetas fiables para
 * ellas (no existen «Street light», «Pole», «Pipe», «Sign» ni «Traffic light»; «Lampshade» es de interiores y «Sink»
 * de cocina). Esas categorías se eligen a mano.
 */
val ETIQUETAS_POR_CATEGORIA: Map<String, String> = mapOf(
    // Pistas y veredas
    "road" to "vial",
    "asphalt" to "vial",
    "infrastructure" to "vial",
    // Residuos
    "junk" to "residuos",
    "bag" to "residuos",
    // Accesibilidad
    "stairs" to "accesibilidad",
    "handrail" to "accesibilidad",
    // Parques y áreas verdes
    // Solo etiquetas propias de un parque: «Park», «Garden», «Bench» o «Branch» salen en casi cualquier foto al aire
    // libre y le quitarían la sugerencia a «Road» o «Junk».
    "playground" to "parques",
    "swing" to "parques",
)

/**
 * La categoría de la etiqueta que encaja con más confianza, si esa confianza llega a [CONFIANZA_MINIMA_SUGERENCIA].
 * `null` si ninguna etiqueta encaja, si la mejor no llega al mínimo o si dos categorías distintas empatan arriba
 * (una adivinanza ambigua no se muestra). Las confianzas fuera de 0 a 1 se descartan.
 *
 * Devuelve el `service_code`: quien la muestra la resuelve contra las categorías activas que cargó, así que una
 * categoría desactivada nunca se sugiere.
 */
fun sugerirCategoria(etiquetas: List<EtiquetaImagen>): SugerenciaCategoria? {
    val mejorPorCategoria = etiquetas
        .filter { it.confianza in 0f..1f } // también descarta NaN
        .mapNotNull { etiqueta -> ETIQUETAS_POR_CATEGORIA[etiqueta.texto.lowercase()]?.let { it to etiqueta.confianza } }
        .groupBy({ it.first }, { it.second })
        .mapValues { (_, confianzas) -> confianzas.max() }
    val mejor = mejorPorCategoria.maxByOrNull { it.value } ?: return null
    if (mejor.value < CONFIANZA_MINIMA_SUGERENCIA) return null
    if (mejorPorCategoria.count { it.value == mejor.value } > 1) return null
    return SugerenciaCategoria(mejor.key, mejor.value)
}
