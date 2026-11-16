package pe.civika.app.feature.mapa

import kotlin.test.Test
import kotlin.test.assertEquals

class MarcadoresTest {

    @Test
    fun `el texto del grupo muestra el numero y abrevia desde mil`() {
        assertEquals("2", textoGrupo(2))
        assertEquals("500", textoGrupo(500))
        assertEquals("999", textoGrupo(999))
        assertEquals("1k", textoGrupo(1000))
        assertEquals("12k", textoGrupo(12_345))
    }

    @Test
    fun `el grupo crece con la cantidad de puntos`() {
        assertEquals(40f, ladoGrupoDp(2))
        assertEquals(40f, ladoGrupoDp(9))
        assertEquals(48f, ladoGrupoDp(10))
        assertEquals(48f, ladoGrupoDp(49))
        assertEquals(56f, ladoGrupoDp(50))
        assertEquals(56f, ladoGrupoDp(500))
    }

    @Test
    fun `una categoria sin icono propio se dibuja como vial`() {
        assertEquals("residuos", categoriaDeMarcador("residuos"))
        assertEquals("accesibilidad", categoriaDeMarcador("accesibilidad"))
        assertEquals("vial", categoriaDeMarcador("alumbrado"))
    }
}
