package pe.civika.app.widget

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import pe.civika.app.FakeActualizadorWidget
import pe.civika.app.Mundo
import pe.civika.shared.domain.EstadoEnvio
import pe.civika.shared.domain.ReportePendiente
import pe.civika.shared.domain.TipoEnvio
import pe.civika.shared.domain.usuario
import kotlin.test.Test
import kotlin.test.assertEquals

/** ADR-25: cuándo se redibuja el widget sin que nadie lo pida (sesión y cola). */
@OptIn(ExperimentalCoroutinesApi::class)
class RefrescoWidgetTest {

    private val mundo = Mundo(sesion = false)
    private val widget = FakeActualizadorWidget()

    @Test
    fun seRedibujaAlArrancarAlEntrarYAlSalirDeLaCuenta() = runTest(UnconfinedTestDispatcher()) {
        RefrescoWidget(widget, mundo.auth, mundo.cola, backgroundScope).iniciar()
        assertEquals(1, widget.veces) // al arrancar el proceso

        mundo.auth.iniciarSesion(mundo.usuario.correo, "contrasena-segura")
        assertEquals(2, widget.veces)

        mundo.auth.cerrarSesion()
        assertEquals(3, widget.veces) // sin sesión no debe quedar a la vista el último reporte
    }

    @Test
    fun seRedibujaCuandoCambiaLoQueEsperaEnLaColaPeroNoSiNoCambia() = runTest(UnconfinedTestDispatcher()) {
        mundo.auth.iniciarSesion(mundo.usuario.correo, "contrasena-segura")
        val usuarioId = checkNotNull(mundo.auth.sesion.value.usuario).id
        RefrescoWidget(widget, mundo.auth, mundo.cola, backgroundScope).iniciar()
        val alArrancar = widget.veces

        mundo.cola.encolar(pendiente(usuarioId))
        assertEquals(alArrancar + 1, widget.veces)

        mundo.cola.actualizar("cliente-1") { it.copy(intentos = 1) } // otro intento, mismo estado: no se ve
        assertEquals(alArrancar + 1, widget.veces)

        mundo.cola.actualizar("cliente-1") { it.copy(estado = EstadoEnvio.ENVIANDO) }
        assertEquals(alArrancar + 2, widget.veces)

        mundo.cola.actualizar("cliente-1") { it.copy(estado = EstadoEnvio.ENVIADO) } // sale de lo que espera
        assertEquals(alArrancar + 3, widget.veces)

        mundo.cola.actualizar("cliente-1") { it.copy(codigo = "CVK-000132") } // ya enviado: no cuenta
        mundo.cola.encolar(pendiente("otra-persona").copy(clienteId = "cliente-2")) // la cola de otra cuenta
        assertEquals(alArrancar + 3, widget.veces)
    }

    @Test
    fun arrancarloDosVecesNoRedibujaDosVeces() = runTest(UnconfinedTestDispatcher()) {
        val refresco = RefrescoWidget(widget, mundo.auth, mundo.cola, backgroundScope)

        refresco.iniciar()
        refresco.iniciar()

        assertEquals(1, widget.veces)
    }

    private fun pendiente(usuarioId: String) = ReportePendiente(
        clienteId = "cliente-1",
        usuarioId = usuarioId,
        tipo = TipoEnvio.NUEVO,
        latitud = -12.0565,
        longitud = -77.0844,
        categoriaId = 2,
        categoriaNombre = "Residuos",
        descripcion = "Bolsas de basura junto a la puerta 3",
        fotos = listOf("/reportes/cliente-1/0.jpg"),
    )
}
