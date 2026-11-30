package pe.civika.shared.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** ADR-13: la sugerencia se registra completa (categoría y confianza de 0 a 1) o no se registra. */
class SugerenciaRegistradaTest {

    @Test
    fun conCategoriaYConfianzaValidaSeRegistra() {
        assertEquals(SugerenciaRegistrada(categoriaId = 2, confianza = 0.82f), SugerenciaRegistrada.de(2, 0.82f))
    }

    @Test
    fun sinCategoriaOSinConfianzaNoHaySugerencia() {
        assertNull(SugerenciaRegistrada.de(null, 0.82f))
        assertNull(SugerenciaRegistrada.de(2, null))
    }

    @Test
    fun unaConfianzaFueraDeCeroAUnoNoEsUnaSugerencia() {
        // NaN ni siquiera es JSON válido: PostgREST rechazaría el envío entero por un dato opcional.
        for (confianza in listOf(Float.NaN, 1.5f, -0.1f)) {
            assertNull(SugerenciaRegistrada.de(2, confianza), "confianza $confianza")
            assertFailsWith<IllegalArgumentException> { SugerenciaRegistrada(2, confianza) }
        }
    }
}
