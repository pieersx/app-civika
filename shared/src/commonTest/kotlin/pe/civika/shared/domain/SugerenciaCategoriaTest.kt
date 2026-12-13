package pe.civika.shared.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SugerenciaCategoriaTest {

    @Test
    fun unaPistaSugierePistasYVeredas() {
        val sugerencia = sugerirCategoria(listOf(EtiquetaImagen("Road", 0.82f)))

        assertEquals(SugerenciaCategoria("vial", 0.82f), sugerencia)
    }

    @Test
    fun ganaLaCategoriaDeLaEtiquetaQueEncajaConMasConfianza() {
        val etiquetas = listOf(
            EtiquetaImagen("Sky", 0.95f), // no encaja con ninguna categoría
            EtiquetaImagen("Road", 0.66f),
            EtiquetaImagen("Junk", 0.74f),
        )

        assertEquals(SugerenciaCategoria("residuos", 0.74f), sugerirCategoria(etiquetas))
    }

    @Test
    fun unaEscaleraSugiereAccesibilidad() {
        val sugerencia = sugerirCategoria(listOf(EtiquetaImagen("Stairs", 0.9f), EtiquetaImagen("Handrail", 0.7f)))

        assertEquals(SugerenciaCategoria("accesibilidad", 0.9f), sugerencia)
    }

    @Test
    fun porDebajoDe06NoSeSugiereNada() {
        assertNull(sugerirCategoria(listOf(EtiquetaImagen("Junk", 0.59f), EtiquetaImagen("Road", 0.4f))))
    }

    @Test
    fun conExactamente06SiSeSugiere() {
        assertEquals(SugerenciaCategoria("residuos", 0.6f), sugerirCategoria(listOf(EtiquetaImagen("Junk", 0.6f))))
    }

    @Test
    fun sinEtiquetasQueEncajenNoSeSugiereNada() {
        assertNull(sugerirCategoria(listOf(EtiquetaImagen("Cat", 0.97f), EtiquetaImagen("Sky", 0.9f))))
        assertNull(sugerirCategoria(emptyList()))
    }

    @Test
    fun elTextoDeLaEtiquetaNoDistingueMayusculas() {
        assertEquals("vial", sugerirCategoria(listOf(EtiquetaImagen("ASPHALT", 0.7f)))?.serviceCode)
    }

    @Test
    fun siDosCategoriasEmpatanArribaNoSeSugiereNada() {
        val empate = listOf(EtiquetaImagen("Road", 0.8f), EtiquetaImagen("Junk", 0.8f), EtiquetaImagen("Stairs", 0.65f))

        assertNull(sugerirCategoria(empate))
    }

    @Test
    fun unaConfianzaInvalidaSeIgnora() {
        val etiquetas = listOf(EtiquetaImagen("Road", Float.NaN), EtiquetaImagen("Asphalt", 1.3f), EtiquetaImagen("Junk", 0.7f))

        assertEquals(SugerenciaCategoria("residuos", 0.7f), sugerirCategoria(etiquetas))
    }

    @Test
    fun unEmpateEntreEtiquetasDeLaMismaCategoriaNoEsAmbiguo() {
        val etiquetas = listOf(EtiquetaImagen("Road", 0.8f), EtiquetaImagen("Asphalt", 0.8f), EtiquetaImagen("Junk", 0.7f))

        assertEquals(SugerenciaCategoria("vial", 0.8f), sugerirCategoria(etiquetas))
    }

    @Test
    fun unJuegoInfantilSugiereParquesYAreasVerdes() {
        assertEquals(SugerenciaCategoria("parques", 0.7f), sugerirCategoria(listOf(EtiquetaImagen("Playground", 0.7f))))
        assertEquals("parques", sugerirCategoria(listOf(EtiquetaImagen("Swing", 0.7f)))?.serviceCode)
    }

    @Test
    fun lasEtiquetasDeCualquierFotoAlAireLibreNoSugierenParques() {
        // Un bache junto a un árbol: «Branch» o «Park» salen en casi toda foto de exterior y no deben ganarle a «Road».
        val etiquetas = listOf(EtiquetaImagen("Branch", 0.85f), EtiquetaImagen("Road", 0.75f))

        assertEquals("vial", sugerirCategoria(etiquetas)?.serviceCode)
        assertEquals(null, sugerirCategoria(listOf(EtiquetaImagen("Park", 0.9f), EtiquetaImagen("Bench", 0.8f))))
    }

    @Test
    fun soloSeSugierenCategoriasQueExisten() {
        val codigos = CategoriasPiloto.todas.map { it.serviceCode }.toSet()

        assertTrue(ETIQUETAS_POR_CATEGORIA.values.all { it in codigos })
    }

    @Test
    fun lasEtiquetasMapeadasSonDelModeloBaseDeMlKit() {
        // Copia de las etiquetas del modelo base que usa la tabla (developers.google.com/ml-kit/vision/image-labeling/
        // label-map). Si alguien añade una etiqueta inventada («streetlight», «sign»), esta prueba falla.
        val delModeloBase = setOf(
            "road", "asphalt", "infrastructure", "junk", "bag", "stairs", "handrail",
            "playground", "swing",
        )

        assertTrue(ETIQUETAS_POR_CATEGORIA.keys.all { it in delModeloBase }, "${ETIQUETAS_POR_CATEGORIA.keys - delModeloBase}")
    }
}
