package pe.civika.shared.domain

import kotlin.time.Instant

/** Lo que muestra el widget de la pantalla de inicio (ADR-25). */
sealed interface EstadoWidget {
    /** Sin sesión: el widget invita a ingresar en vez de mostrar un error. */
    data object InvitarAIngresar : EstadoWidget

    /** Con sesión, pero todavía no reportó nada: el widget invita a hacer el primer reporte. */
    data object SinReportes : EstadoWidget

    /** No se pudo saber (sin señal o la sesión aún no se leyó) y no hay nada en la cola: no se afirma nada. */
    data object NoDisponible : EstadoWidget

    /** El último reporte del ciudadano: [incidenteId] permite abrir su detalle si ya llegó al servidor. */
    data class UltimoReporte(
        val titulo: String,
        val situacion: SituacionReporte,
        val fecha: Instant?,
        val incidenteId: String?,
    ) : EstadoWidget
}

/** Dónde está el reporte: ya es un incidente con su estado, o todavía espera en la cola del celular. */
sealed interface SituacionReporte {
    data class EnServidor(val estado: Estado) : SituacionReporte

    data class EnCola(val envio: EstadoEnvio) : SituacionReporte
}

/**
 * Qué muestra el widget: el último reporte del ciudadano. [misIncidentes] es `null` cuando no se pudo leer la lista
 * del servidor; de ella solo cuentan los incidentes que reportó, no los que apoyó.
 *
 * Lo que todavía espera en [enCola] (pendiente, enviándose o con error) va primero: es lo que el ciudadano necesita
 * seguir, y así un reloj del celular atrasado no lo esconde detrás de un reporte anterior del servidor.
 */
fun estadoDelWidget(
    sesion: EstadoSesion,
    misIncidentes: List<MiIncidente>?,
    enCola: List<ReportePendiente>,
): EstadoWidget {
    val usuario = when (sesion) {
        EstadoSesion.Cargando -> return EstadoWidget.NoDisponible
        EstadoSesion.SinSesion -> return EstadoWidget.InvitarAIngresar
        is EstadoSesion.Activa -> sesion.usuario
    }
    // «Es el mismo problema» se une a un incidente ajeno: como en el servidor, cuenta como apoyo, no como reporte.
    val propios = enCola.filter { it.usuarioId == usuario.id && it.tipo == TipoEnvio.NUEVO }

    propios.filter { it.estado != EstadoEnvio.ENVIADO }
        .maxByOrNull { it.creadoEnMs }
        ?.let { return enEspera(it) }

    val delServidor = misIncidentes.orEmpty()
        .filter { it.relacion == Relacion.AUTOR }
        .map {
            EstadoWidget.UltimoReporte(
                titulo = it.incidente.titulo,
                situacion = SituacionReporte.EnServidor(it.incidente.estado),
                fecha = it.desde,
                incidenteId = it.incidente.id,
            )
        }
    val idsDelServidor = delServidor.mapNotNull { it.incidenteId }.toSet()
    // Un envío ya entregado solo aporta si la lista del servidor se leyó y todavía no lo trae: sin señal, el estado
    // que guardó al enviarse puede tener semanas, y si ya está en la lista manda el servidor.
    val entregados = if (misIncidentes == null) {
        emptyList()
    } else {
        propios
            .filter { it.estado == EstadoEnvio.ENVIADO && it.incidenteCreadoId != null && it.incidenteCreadoId !in idsDelServidor }
            .map {
                EstadoWidget.UltimoReporte(
                    titulo = tituloDe(it),
                    situacion = SituacionReporte.EnServidor(it.estadoIncidente ?: Estado.REPORTADO),
                    fecha = Instant.fromEpochMilliseconds(it.creadoEnMs),
                    incidenteId = it.incidenteCreadoId,
                )
            }
    }
    return (delServidor + entregados).maxByOrNull { it.fecha ?: Instant.DISTANT_PAST }
        ?: if (misIncidentes == null) EstadoWidget.NoDisponible else EstadoWidget.SinReportes
}

private fun enEspera(envio: ReportePendiente) = EstadoWidget.UltimoReporte(
    titulo = tituloDe(envio),
    situacion = SituacionReporte.EnCola(envio.estado),
    fecha = Instant.fromEpochMilliseconds(envio.creadoEnMs),
    incidenteId = null,
)

/** Como en `mis_incidentes`: la descripción en una sola línea y hasta 80 caracteres, o la categoría si está vacía. */
private fun tituloDe(envio: ReportePendiente): String =
    envio.descripcion.trim().replace(Regex("\\s+"), " ").take(80).ifBlank { envio.categoriaNombre }
