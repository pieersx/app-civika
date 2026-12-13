package pe.civika.app.feature.incidente

import pe.civika.shared.domain.CategoriasPiloto
import pe.civika.shared.domain.DetalleIncidente
import pe.civika.shared.domain.Estado
import pe.civika.shared.domain.EventoHistorial
import pe.civika.shared.domain.Incidente
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/** La línea de tiempo del detalle (ADR-26): reportado → derivado a X (o en revisión) → en atención → resuelto. */
class LineaDeTiempoTest {

    private val creado = Instant.parse("2026-12-01T10:00:00Z")

    private fun detalle(
        estado: Estado,
        historial: List<Pair<Estado, Int>>,
        entidadCorta: String? = "UNMSM",
        diasAbierto: Int = 3,
    ) = DetalleIncidente(
        incidente = Incidente(
            id = "demo-1",
            codigo = "CVK-000001",
            titulo = "Vereda rota",
            categoria = CategoriasPiloto.VIAL, // plazo objetivo de 15 días
            estado = estado,
            apoyos = 0,
            diasAbierto = diasAbierto,
            zona = "Ciudad Universitaria UNMSM",
            creadoEn = creado,
            entidadCorta = entidadCorta,
        ),
        descripcion = null,
        entidad = entidadCorta?.let { "Universidad Nacional Mayor de San Marcos" },
        yoApoyo = false,
        esMio = false,
        miVerificacion = null,
        motivoRechazo = null,
        historial = historial.map { (e, dia) -> EventoHistorial(e, creado + dia.days) },
    )

    @Test
    fun recienDerivadoMuestraReportadoYDerivadoCumplidosYElPlazoEnElActual() {
        val pasos = lineaDeTiempo(detalle(Estado.DERIVADO, listOf(Estado.DERIVADO to 0)))

        assertEquals(listOf(TipoPaso.REPORTADO, TipoPaso.DERIVADO, TipoPaso.EN_ATENCION, TipoPaso.RESUELTO), pasos.map { it.tipo })
        assertEquals(listOf(EstadoPaso.CUMPLIDO, EstadoPaso.ACTUAL, EstadoPaso.PENDIENTE, EstadoPaso.PENDIENTE), pasos.map { it.estado })
        assertEquals(creado, pasos[0].fecha)
        assertEquals("UNMSM", pasos[1].entidad)
        assertEquals(creado, pasos[1].fecha)
        assertEquals(Plazo.Quedan(12), pasos[1].plazo)
        assertNull(pasos[2].fecha)
    }

    @Test
    fun conElPlazoVencidoLoDiceEnElPasoActual() {
        val pasos = lineaDeTiempo(detalle(Estado.EN_ATENCION, listOf(Estado.DERIVADO to 0, Estado.EN_ATENCION to 1), diasAbierto = 18))

        val actual = pasos.single { it.estado == EstadoPaso.ACTUAL }
        assertEquals(TipoPaso.EN_ATENCION, actual.tipo)
        assertEquals(Plazo.Vencido(3), actual.plazo)
        assertEquals(creado + 1.days, actual.fecha)
    }

    @Test
    fun resueltoDiceEnCuantosDiasSeResolvio() {
        val pasos = lineaDeTiempo(
            detalle(Estado.RESUELTO, listOf(Estado.DERIVADO to 0, Estado.EN_ATENCION to 1, Estado.RESUELTO to 4)),
        )

        assertEquals(listOf(EstadoPaso.CUMPLIDO, EstadoPaso.CUMPLIDO, EstadoPaso.CUMPLIDO, EstadoPaso.ACTUAL), pasos.map { it.estado })
        assertEquals(Plazo.ResueltoEn(4), pasos.last().plazo)
    }

    @Test
    fun siPasoPorModeracionElSegundoPasoEsEnRevision() {
        val pasos = lineaDeTiempo(detalle(Estado.EN_REVISION, listOf(Estado.EN_REVISION to 0), entidadCorta = null))

        assertEquals(TipoPaso.EN_REVISION, pasos[1].tipo)
        assertEquals(EstadoPaso.ACTUAL, pasos[1].estado)
        assertEquals(Plazo.Quedan(12), pasos[1].plazo)
    }

    @Test
    fun siModeracionLoDerivoDespuesSeVeElDerivado() {
        val pasos = lineaDeTiempo(detalle(Estado.DERIVADO, listOf(Estado.EN_REVISION to 0, Estado.DERIVADO to 2)))

        assertEquals(TipoPaso.DERIVADO, pasos[1].tipo)
        assertEquals(creado + 2.days, pasos[1].fecha)
    }

    @Test
    fun rechazadoTerminaEnRechazadoSinPasosFuturos() {
        val pasos = lineaDeTiempo(detalle(Estado.RECHAZADO, listOf(Estado.EN_REVISION to 0, Estado.RECHAZADO to 1), entidadCorta = null))

        assertEquals(listOf(TipoPaso.REPORTADO, TipoPaso.EN_REVISION, TipoPaso.RECHAZADO), pasos.map { it.tipo })
        assertEquals(EstadoPaso.ACTUAL, pasos.last().estado)
        assertNull(pasos.last().plazo)
    }

    @Test
    fun reportadoSinMasEsElPasoActual() {
        val pasos = lineaDeTiempo(detalle(Estado.REPORTADO, listOf(Estado.REPORTADO to 0), entidadCorta = null))

        assertEquals(EstadoPaso.ACTUAL, pasos[0].estado)
        assertEquals(TipoPaso.DERIVADO, pasos[1].tipo)
        assertNull(pasos[1].entidad)
        assertEquals(EstadoPaso.PENDIENTE, pasos[1].estado)
    }

    @Test
    fun siLaEntidadLoDevuelveARevisionElPasoActualEsEnRevisionDespuesDeLoYaHecho() {
        val pasos = lineaDeTiempo(
            detalle(Estado.EN_REVISION, listOf(Estado.DERIVADO to 0, Estado.EN_ATENCION to 1, Estado.EN_REVISION to 2)),
        )

        assertEquals(
            listOf(TipoPaso.REPORTADO, TipoPaso.DERIVADO, TipoPaso.EN_ATENCION, TipoPaso.EN_REVISION, TipoPaso.RESUELTO),
            pasos.map { it.tipo },
        )
        assertEquals(
            listOf(EstadoPaso.CUMPLIDO, EstadoPaso.CUMPLIDO, EstadoPaso.CUMPLIDO, EstadoPaso.ACTUAL, EstadoPaso.PENDIENTE),
            pasos.map { it.estado },
        )
        assertEquals(creado + 2.days, pasos[3].fecha)
    }
}
