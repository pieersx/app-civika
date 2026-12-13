package pe.civika.app.feature.mapa

import pe.civika.app.ui.components.iconoDeCategoria
import pe.civika.shared.domain.CategoriasPiloto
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
    fun `las siete categorias del piloto tienen icono propio y una desconocida se dibuja como vial`() {
        CategoriasPiloto.todas.forEach { assertEquals(it.serviceCode, categoriaDeMarcador(it.serviceCode)) }
        assertEquals("vial", categoriaDeMarcador("otra"))
    }

    @Test
    fun `cada categoria del piloto tiene un icono distinto`() {
        val iconos = CategoriasPiloto.todas.map { iconoDeCategoria(it.serviceCode) }
        assertEquals(iconos.size, iconos.toSet().size)
    }
}
