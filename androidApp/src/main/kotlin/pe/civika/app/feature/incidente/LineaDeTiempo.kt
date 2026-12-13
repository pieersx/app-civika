package pe.civika.app.feature.incidente

import pe.civika.shared.domain.DetalleIncidente
import pe.civika.shared.domain.Estado
import pe.civika.shared.domain.FAMILIAS_POR_ATENDER
import kotlin.time.Instant

/** Los pasos que puede tener la línea de tiempo del detalle (ADR-26). */
enum class TipoPaso { REPORTADO, DERIVADO, EN_REVISION, EN_ATENCION, RESUELTO, RECHAZADO }

enum class EstadoPaso { CUMPLIDO, ACTUAL, PENDIENTE }

/** Lo que se dice del plazo objetivo junto al paso actual. */
sealed interface Plazo {
    data class Quedan(val dias: Int) : Plazo

    data class Vencido(val dias: Int) : Plazo

    data class ResueltoEn(val dias: Int) : Plazo
}

/** Un paso: los cumplidos llevan su fecha; el actual, además, el [plazo]; los pendientes, nada. */
data class PasoLinea(
    val tipo: TipoPaso,
    val estado: EstadoPaso,
    val fecha: Instant? = null,
    /** Solo en [TipoPaso.DERIVADO]: el nombre corto de la entidad, si ya la tiene. */
    val entidad: String? = null,
    val plazo: Plazo? = null,
)

/**
 * Reportado → Derivado a X (o En revisión, si pasó por moderación) → En atención → Resuelto (o Rechazado). Se arma con
 * el estado actual y el `historial_publico`; el plazo es el de la categoría ([pe.civika.shared.domain.Incidente.diasParaElPlazo]).
 */
fun lineaDeTiempo(detalle: DetalleIncidente): List<PasoLinea> {
    val incidente = detalle.incidente
    val actual = incidente.estado
    val vistos = detalle.historial.map { it.estado }.toSet() + actual
    fun fechaDe(estado: Estado): Instant? = detalle.historial.lastOrNull { it.estado == estado }?.fecha

    val derivado = Estado.DERIVADO in vistos || actual == Estado.EN_ATENCION || actual == Estado.RESUELTO
    val enRevision = !derivado && Estado.EN_REVISION in vistos
    val segundo = if (enRevision) TipoPaso.EN_REVISION else TipoPaso.DERIVADO
    val rechazado = actual == Estado.RECHAZADO
    // La entidad lo devolvió a moderación: lo ya hecho queda cumplido y «En revisión» es el paso actual.
    val devuelto = derivado && actual == Estado.EN_REVISION
    val tipos = buildList {
        add(TipoPaso.REPORTADO)
        if (!rechazado || derivado || enRevision) add(segundo)
        if (devuelto) {
            if (Estado.EN_ATENCION in vistos) add(TipoPaso.EN_ATENCION)
            add(TipoPaso.EN_REVISION)
        } else if (!rechazado || Estado.EN_ATENCION in vistos) {
            add(TipoPaso.EN_ATENCION)
        }
        add(if (rechazado) TipoPaso.RECHAZADO else TipoPaso.RESUELTO)
    }
    val indiceActual = tipos.indexOf(actual.comoPaso()).takeIf { it >= 0 } ?: tipos.indexOf(segundo)

    return tipos.mapIndexed { indice, tipo ->
        val estado = when {
            indice < indiceActual -> EstadoPaso.CUMPLIDO
            indice == indiceActual -> EstadoPaso.ACTUAL
            else -> EstadoPaso.PENDIENTE
        }
        PasoLinea(
            tipo = tipo,
            estado = estado,
            fecha = if (estado == EstadoPaso.PENDIENTE) null else tipo.fechaEn(incidente.creadoEn, ::fechaDe),
            entidad = incidente.entidadCorta.takeIf { tipo == TipoPaso.DERIVADO },
            plazo = if (estado == EstadoPaso.ACTUAL) plazoDe(detalle, fechaDe(Estado.RESUELTO)) else null,
        )
    }
}

private fun Estado.comoPaso(): TipoPaso = when (this) {
    Estado.REPORTADO -> TipoPaso.REPORTADO
    Estado.EN_REVISION -> TipoPaso.EN_REVISION
    Estado.DERIVADO -> TipoPaso.DERIVADO
    Estado.EN_ATENCION -> TipoPaso.EN_ATENCION
    Estado.RESUELTO -> TipoPaso.RESUELTO
    Estado.RECHAZADO -> TipoPaso.RECHAZADO
}

private fun TipoPaso.fechaEn(creadoEn: Instant?, fechaDe: (Estado) -> Instant?): Instant? = when (this) {
    TipoPaso.REPORTADO -> creadoEn ?: fechaDe(Estado.REPORTADO)
    TipoPaso.DERIVADO -> fechaDe(Estado.DERIVADO)
    TipoPaso.EN_REVISION -> fechaDe(Estado.EN_REVISION)
    TipoPaso.EN_ATENCION -> fechaDe(Estado.EN_ATENCION)
    TipoPaso.RESUELTO -> fechaDe(Estado.RESUELTO)
    TipoPaso.RECHAZADO -> fechaDe(Estado.RECHAZADO)
}

private fun plazoDe(detalle: DetalleIncidente, resueltoEn: Instant?): Plazo? {
    val incidente = detalle.incidente
    return when {
        incidente.estado == Estado.RESUELTO -> {
            val creado = incidente.creadoEn
            val dias = if (creado != null && resueltoEn != null) (resueltoEn - creado).inWholeDays.toInt() else incidente.diasAbierto
            Plazo.ResueltoEn(dias.coerceAtLeast(0))
        }
        incidente.estado.familia in FAMILIAS_POR_ATENDER -> {
            val dias = incidente.diasParaElPlazo
            if (dias >= 0) Plazo.Quedan(dias) else Plazo.Vencido(-dias)
        }
        else -> null
    }
}
