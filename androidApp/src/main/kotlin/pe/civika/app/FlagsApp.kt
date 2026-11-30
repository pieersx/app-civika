package pe.civika.app

/**
 * Funciones que se encienden o apagan al compilar (todas encendidas por defecto). Koin la arma con `BuildConfig`; las
 * pruebas, con lo que necesiten.
 *
 * @property sugerenciaCategoria la sugerencia de categoría con ML Kit (ADR-13). Se apaga con
 *   `civika.sugerenciaCategoria=false` en `gradle.properties` (o con `-P` al compilar).
 */
data class FlagsApp(val sugerenciaCategoria: Boolean = true)
