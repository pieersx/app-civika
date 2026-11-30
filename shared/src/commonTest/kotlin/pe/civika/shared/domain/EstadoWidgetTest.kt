package pe.civika.shared.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class EstadoWidgetTest {

    private val ana = EstadoSesion.Activa(Usuario("u-ana", "Ana", "ana@unmsm.edu.pe"))

    @Test
    fun sinSesionInvitaAIngresar() {
        assertEquals(EstadoWidget.InvitarAIngresar, estadoDelWidget(EstadoSesion.SinSesion, misIncidentes = null, enCola = emptyList()))
    }

    @Test
    fun muestraElReporteMasRecienteDelQueEsAutor() {
        val mios = listOf(
            mio("i-1", "Bache en la puerta 3", Estado.RESUELTO, desde = "2026-11-02T10:00:00Z"),
            mio("i-2", "Basura junto al comedor", Estado.EN_ATENCION, desde = "2026-11-20T15:30:00Z"),
            mio("i-3", "Rampa bloqueada", Estado.DERIVADO, desde = "2026-11-10T08:00:00Z"),
        )

        val estado = estadoDelWidget(ana, mios, enCola = emptyList())

        assertEquals(
            EstadoWidget.UltimoReporte(
                titulo = "Basura junto al comedor",
                situacion = SituacionReporte.EnServidor(Estado.EN_ATENCION),
                fecha = Instant.parse("2026-11-20T15:30:00Z"),
                incidenteId = "i-2",
            ),
            estado,
        )
    }

    @Test
    fun unApoyoNoCuentaComoSuReporte() {
        val mios = listOf(
            mio("i-1", "Bache en la puerta 3", Estado.REPORTADO, desde = "2026-11-02T10:00:00Z"),
            mio("i-9", "Poste caído que apoyé", Estado.EN_ATENCION, desde = "2026-11-25T10:00:00Z", relacion = Relacion.APOYO),
        )

        val estado = estadoDelWidget(ana, mios, enCola = emptyList()) as EstadoWidget.UltimoReporte

        assertEquals("i-1", estado.incidenteId)
    }

    @Test
    fun sinReportesPropiosLoDice() {
        val soloApoyos = listOf(mio("i-9", "Poste caído", Estado.EN_ATENCION, desde = "2026-11-25T10:00:00Z", relacion = Relacion.APOYO))

        assertEquals(EstadoWidget.SinReportes, estadoDelWidget(ana, soloApoyos, enCola = emptyList()))
        assertEquals(EstadoWidget.SinReportes, estadoDelWidget(ana, emptyList(), enCola = emptyList()))
    }

    @Test
    fun unEnvioEnColaMasNuevoQueLoDelServidorEsElUltimo() {
        val mios = listOf(mio("i-1", "Bache en la puerta 3", Estado.REPORTADO, desde = "2026-11-02T10:00:00Z"))
        val cola = listOf(enCola("c-1", "  Vereda   rota\nfrente a Letras ", creadoEn = "2026-11-28T09:00:00Z"))

        assertEquals(
            EstadoWidget.UltimoReporte(
                titulo = "Vereda rota frente a Letras",
                situacion = SituacionReporte.EnCola(EstadoEnvio.PENDIENTE),
                fecha = Instant.parse("2026-11-28T09:00:00Z"),
                incidenteId = null,
            ),
            estadoDelWidget(ana, mios, cola),
        )
    }

    @Test
    fun unEnvioYaEntregadoMuestraElEstadoDelServidor() {
        // El reloj del celular va un minuto adelantado: el envío local parece más nuevo que su propio incidente.
        val mios = listOf(mio("i-7", "Vereda rota frente a Letras", Estado.EN_ATENCION, desde = "2026-11-28T09:00:00Z"))
        val cola = listOf(
            enCola(
                "c-1", "Vereda rota frente a Letras", creadoEn = "2026-11-28T09:01:00Z",
                estado = EstadoEnvio.ENVIADO, incidenteCreadoId = "i-7", estadoIncidente = Estado.REPORTADO,
            ),
        )

        val estado = estadoDelWidget(ana, mios, cola) as EstadoWidget.UltimoReporte

        assertEquals(SituacionReporte.EnServidor(Estado.EN_ATENCION), estado.situacion)
        assertEquals("i-7", estado.incidenteId)
    }

    @Test
    fun unEnvioEntregadoQueAunNoEstaEnLaListaUsaLoQueRespondioElServidor() {
        val cola = listOf(
            enCola(
                "c-1", "Vereda rota", creadoEn = "2026-11-28T09:00:00Z",
                estado = EstadoEnvio.ENVIADO, incidenteCreadoId = "i-7", estadoIncidente = Estado.DERIVADO,
            ),
        )

        val estado = estadoDelWidget(ana, emptyList(), cola) as EstadoWidget.UltimoReporte

        assertEquals(SituacionReporte.EnServidor(Estado.DERIVADO), estado.situacion)
        assertEquals("i-7", estado.incidenteId)
    }

    @Test
    fun siNoSePudoLeerLaListaYNoHayNadaEnColaNoAfirmaQueNoHayReportes() {
        assertEquals(EstadoWidget.NoDisponible, estadoDelWidget(ana, misIncidentes = null, enCola = emptyList()))
    }

    @Test
    fun siNoSePudoLeerLaListaMuestraLoQueHayEnCola() {
        val cola = listOf(enCola("c-1", "Vereda rota", creadoEn = "2026-11-28T09:00:00Z", estado = EstadoEnvio.ERROR))

        val estado = estadoDelWidget(ana, misIncidentes = null, enCola = cola) as EstadoWidget.UltimoReporte

        assertEquals(SituacionReporte.EnCola(EstadoEnvio.ERROR), estado.situacion)
    }

    @Test
    fun mientrasSeLeeLaSesionNoInvitaAIngresar() {
        assertEquals(EstadoWidget.NoDisponible, estadoDelWidget(EstadoSesion.Cargando, misIncidentes = null, enCola = emptyList()))
    }

    @Test
    fun unApoyoEnColaNoCuentaComoSuReporte() {
        val mios = listOf(mio("i-1", "Bache en la puerta 3", Estado.REPORTADO, desde = "2026-11-02T10:00:00Z"))
        val cola = listOf(enCola("c-1", "Es el mismo bache", creadoEn = "2026-11-28T09:00:00Z", tipo = TipoEnvio.APOYO))

        val estado = estadoDelWidget(ana, mios, cola) as EstadoWidget.UltimoReporte

        assertEquals("i-1", estado.incidenteId)
    }

    @Test
    fun sinSenalNoMuestraComoActualElEstadoDeUnEnvioViejo() {
        // Se envió hace semanas como «Reportado»; sin señal no se sabe cómo va ahora.
        val cola = listOf(
            enCola(
                "c-1", "Vereda rota", creadoEn = "2026-11-01T09:00:00Z",
                estado = EstadoEnvio.ENVIADO, incidenteCreadoId = "i-7", estadoIncidente = Estado.REPORTADO,
            ),
        )

        assertEquals(EstadoWidget.NoDisponible, estadoDelWidget(ana, misIncidentes = null, enCola = cola))
    }

    @Test
    fun loQueEsperaEnLaColaVaPrimeroAunqueElRelojDelCelularEsteAtrasado() {
        // El celular va 2 h atrasado: el envío pendiente parece anterior al último reporte del servidor.
        val mios = listOf(mio("i-1", "Bache en la puerta 3", Estado.REPORTADO, desde = "2026-11-28T10:00:00Z"))
        val cola = listOf(enCola("c-1", "Vereda rota frente a Letras", creadoEn = "2026-11-28T09:00:00Z"))

        val estado = estadoDelWidget(ana, mios, cola) as EstadoWidget.UltimoReporte

        assertEquals(SituacionReporte.EnCola(EstadoEnvio.PENDIENTE), estado.situacion)
    }

    @Test
    fun unEnvioMarcadoComoEnviadoSinIncidenteNoSeMuestraComoEnElServidor() {
        val mios = listOf(mio("i-1", "Bache en la puerta 3", Estado.REPORTADO, desde = "2026-11-02T10:00:00Z"))
        val cola = listOf(enCola("c-1", "Vereda rota", creadoEn = "2026-11-28T09:00:00Z", estado = EstadoEnvio.ENVIADO))

        val estado = estadoDelWidget(ana, mios, cola) as EstadoWidget.UltimoReporte

        assertEquals("i-1", estado.incidenteId)
    }

    @Test
    fun noMuestraEnviosDeOtraCuentaDelMismoCelular() {
        val cola = listOf(enCola("c-1", "Reporte de Beto", creadoEn = "2026-11-28T09:00:00Z", usuarioId = "u-beto"))

        assertEquals(EstadoWidget.SinReportes, estadoDelWidget(ana, emptyList(), cola))
    }

    private fun enCola(
        clienteId: String,
        descripcion: String,
        creadoEn: String,
        estado: EstadoEnvio = EstadoEnvio.PENDIENTE,
        tipo: TipoEnvio = TipoEnvio.NUEVO,
        incidenteCreadoId: String? = null,
        estadoIncidente: Estado? = null,
        usuarioId: String = "u-ana",
    ) = ReportePendiente(
        clienteId = clienteId,
        usuarioId = usuarioId,
        tipo = tipo,
        latitud = -12.056,
        longitud = -77.084,
        categoriaId = CategoriasPiloto.VIAL.id,
        categoriaNombre = CategoriasPiloto.VIAL.nombre,
        descripcion = descripcion,
        fotos = listOf("foto.jpg"),
        estado = estado,
        creadoEnMs = Instant.parse(creadoEn).toEpochMilliseconds(),
        incidenteCreadoId = incidenteCreadoId,
        estadoIncidente = estadoIncidente,
    )

    private fun mio(id: String, titulo: String, estado: Estado, desde: String?, relacion: Relacion = Relacion.AUTOR) = MiIncidente(
        incidente = Incidente(
            id = id,
            codigo = "CIV-$id",
            titulo = titulo,
            categoria = CategoriasPiloto.VIAL,
            estado = estado,
            apoyos = 0,
            diasAbierto = 1,
            zona = "Ciudad Universitaria UNMSM",
        ),
        relacion = relacion,
        desde = desde?.let(Instant::parse),
    )
}
