package pe.civika.shared.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

class InicioTest {

    private fun incidente(id: String, estado: Estado, lat: Double? = null, lon: Double? = null, categoria: Categoria = CategoriasPiloto.VIAL) =
        Incidente(id, "CVK-$id", "Incidente $id", categoria, estado, apoyos = 0, diasAbierto = 2, zona = "Zona $id", latitud = lat, longitud = lon)

    private fun mio(id: String, estado: Estado, relacion: Relacion, desde: String) =
        MiIncidente(incidente(id, estado), relacion, Instant.parse(desde))

    @Test
    fun elReporteEnCursoEsElPropioMasRecienteQueSigueSinCerrar() {
        val mios = listOf(
            mio("viejo", Estado.EN_ATENCION, Relacion.AUTOR, "2026-11-01T10:00:00Z"),
            mio("nuevo", Estado.DERIVADO, Relacion.AUTOR, "2026-11-20T10:00:00Z"),
            mio("apoyado", Estado.REPORTADO, Relacion.APOYO, "2026-11-25T10:00:00Z"),
            mio("cerrado", Estado.RESUELTO, Relacion.AUTOR, "2026-11-28T10:00:00Z"),
        )

        assertEquals("nuevo", reporteEnCurso(mios)?.id)
    }

    @Test
    fun sinReportesPropiosAbiertosNoHayReporteEnCurso() {
        val mios = listOf(
            mio("apoyado", Estado.REPORTADO, Relacion.APOYO, "2026-11-25T10:00:00Z"),
            mio("rechazado", Estado.RECHAZADO, Relacion.AUTOR, "2026-11-28T10:00:00Z"),
        )

        assertNull(reporteEnCurso(mios))
    }

    @Test
    fun cercaDeTiVaDelMasProximoAlMasLejanoConSuDistanciaYSinCerrados() {
        val desde = Coordenada(-12.0575, -77.0845)
        val incidentes = listOf(
            incidente("lejos", Estado.REPORTADO, -12.0675, -77.0845),
            incidente("cerca", Estado.EN_ATENCION, -12.0585, -77.0845),
            incidente("resuelto", Estado.RESUELTO, -12.0575, -77.0845),
        )

        val cercanos = cercaDeTi(incidentes, desde)

        assertEquals(listOf("cerca", "lejos"), cercanos.map { it.incidente.id })
        assertEquals(111.0, cercanos.first().distanciaM!!, absoluteTolerance = 1.0)
    }

    @Test
    fun cercaDeTiFiltraPorCategoriaYDejaAlFinalLosQueNoTienenUbicacion() {
        val desde = Coordenada(-12.0575, -77.0845)
        val incidentes = listOf(
            incidente("sin-ubicacion", Estado.REPORTADO),
            incidente("residuos", Estado.REPORTADO, -12.0576, -77.0845, CategoriasPiloto.RESIDUOS),
            incidente("vial", Estado.REPORTADO, -12.0580, -77.0845),
        )

        assertEquals(listOf("vial", "sin-ubicacion"), cercaDeTi(incidentes, desde, categoriaId = CategoriasPiloto.VIAL.id).map { it.incidente.id })
        assertNull(cercaDeTi(incidentes, desde).last().distanciaM)
    }
}
