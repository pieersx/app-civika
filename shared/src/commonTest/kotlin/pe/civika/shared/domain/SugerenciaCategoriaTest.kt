package pe.civika.shared.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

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
}
