package pe.civika.app.e2e

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Rule
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import pe.civika.app.MainActivity
import pe.civika.app.R
import pe.civika.shared.di.ALCANCE_APP

/**
 * Base de los E2E (costura S4, ADR-15): la app completa —`MainActivity`, la navegación real, los ViewModels y la
 * cola en Room— en modo demostración, sobre Robolectric y sin emulador.
 *
 * Cada prueba:
 * 1. prepara el [mundo] si hace falta (cortar la [MundoDemo.red], mover el GPS, iniciar sesión por detrás…);
 * 2. llama a [arrancarApp];
 * 3. recorre la app como lo haría una persona, con [tocar], [escribir] y [esperarTexto], buscando por lo que se ve
 *    (textos de `strings.xml` vía [texto], o descripciones de TalkBack), nunca por detalles internos.
 *
 * El tamaño de pantalla es el de un celular común, para que el contenido no quede fuera de la vista.
 */
@RunWith(AndroidJUnit4::class)
@Config(application = CivikaAppPrueba::class, qualifiers = "w411dp-h891dp-xxhdpi")
abstract class PruebaE2E {

    @get:Rule
    val compose = createEmptyComposeRule()

    protected val app: CivikaAppPrueba get() = ApplicationProvider.getApplicationContext()

    /** Datos de ejemplo, red, GPS, fotos y cola de esta prueba. */
    protected val mundo: MundoDemo get() = app.mundo

    private var escenario: ActivityScenario<MainActivity>? = null

    /**
     * `ActivityScenario` reconoce su pantalla comparando la intención con la de arranque: si [entregarIntent] la cambió
     * (`setIntent`), se restaura antes de cerrar o el cierre espera para siempre.
     */
    private var intentDeArranque: Intent? = null

    /** Abre la app como desde el ícono del launcher o, con [intent], como desde un widget o un aviso. */
    protected fun arrancarApp(intent: Intent? = null): ActivityScenario<MainActivity> =
        (if (intent == null) ActivityScenario.launch(MainActivity::class.java) else ActivityScenario.launch<MainActivity>(intent))
            .also { escenario = it }

    /** Con la app ya abierta, le llega [intent] a `onNewIntent` (un widget o un aviso tocado con la app en primer plano). */
    protected fun entregarIntent(intent: Intent) {
        checkNotNull(escenario) { "Primero arrancarApp()" }.onActivity { actividad ->
            if (intentDeArranque == null) intentDeArranque = actividad.intent
            InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(actividad, intent)
        }
    }

    /**
     * Cierra la app en orden: la pantalla, las corrutinas de la app y la cola (esperando el envío en curso) y recién
     * después Room y Koin. Koin se detiene pase lo que pase: si no, la prueba siguiente no podría arrancar.
     */
    @After
    fun cerrarApp() {
        try {
            // Si la pantalla ya no existe, no hay nada que restaurar: el cierre igual tiene que correr.
            intentDeArranque?.let { original -> runCatching { escenario?.onActivity { it.intent = original } } }
            escenario?.close()
        } finally {
            try {
                // La app lanza corrutinas que viven lo que el proceso; aquí el «proceso» termina con la prueba.
                GlobalContext.getOrNull()?.get<CoroutineScope>(ALCANCE_APP)?.cancel()
                mundo.cerrar()
            } finally {
                stopKoin()
            }
        }
        mundo.sync.fallas.firstOrNull()?.let { throw AssertionError("El envío de la cola falló", it) }
    }

    // ------------------------------------------------------------------ Lo que ve y hace una persona

    protected fun texto(@StringRes id: Int, vararg argumentos: Any): String = app.getString(id, *argumentos)

    /**
     * Espera (con la UI y las corrutinas en marcha) a que aparezca un texto completo, o una parte de un texto si
     * [parcial] es `true`.
     */
    protected fun esperarTexto(texto: String, parcial: Boolean = false, tiempoMs: Long = ESPERA_MS) {
        esperar(hasText(texto, substring = parcial), tiempoMs)
    }

    /** Espera a que haya al menos un elemento que cumpla [condicion] (texto, descripción, `testTag`…). */
    protected fun esperar(condicion: SemanticsMatcher, tiempoMs: Long = ESPERA_MS) {
        try {
            compose.waitUntil(tiempoMs) { compose.onAllNodes(condicion).fetchSemanticsNodes().isNotEmpty() }
        } catch (e: ComposeTimeoutException) {
            throw AssertionError("Tras $tiempoMs ms no apareció en pantalla: ${condicion.description}", e)
        }
    }

    /** Espera a que ya no se vea ningún elemento con ese texto completo. */
    protected fun esperarQueDesaparezca(texto: String, tiempoMs: Long = ESPERA_MS) {
        try {
            compose.waitUntil(tiempoMs) { compose.onAllNodes(hasText(texto)).fetchSemanticsNodes().isEmpty() }
        } catch (e: ComposeTimeoutException) {
            throw AssertionError("Tras $tiempoMs ms sigue en pantalla: $texto", e)
        }
    }

    /** Toca el único elemento tocable con ese texto o esa descripción de TalkBack. */
    protected fun tocar(textoODescripcion: String) {
        val tocable = (hasText(textoODescripcion) or hasContentDescription(textoODescripcion)) and hasClickAction()
        esperar(tocable)
        compose.onNode(tocable).visible().performClick()
    }

    /** Escribe en el campo cuya etiqueta es [etiqueta]. */
    protected fun escribir(etiqueta: String, valor: String) {
        val campo = hasSetTextAction() and hasText(etiqueta)
        esperar(campo)
        compose.onNode(campo).visible().performTextInput(valor)
    }

    /** Si está dentro de algo desplazable, se desplaza hasta él; si no, ya está a la vista. */
    private fun SemanticsNodeInteraction.visible(): SemanticsNodeInteraction = apply {
        val desplazable = fetchSemanticsNode().let { nodo ->
            generateSequence(nodo.parent) { it.parent }.any { SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollBy).matches(it) }
        }
        if (desplazable) performScrollTo()
    }

    // ------------------------------------------------------------------ Pasos que se repiten entre flujos

    /** Desde la bienvenida, inicia sesión con la interfaz. Para empezar ya con sesión, usa [MundoDemo.iniciarSesion]. */
    protected fun iniciarSesionDesdeBienvenida(correo: String = MundoDemo.CORREO, contrasena: String = MundoDemo.CONTRASENA) {
        tocar(texto(R.string.iniciar_sesion))
        escribir(texto(R.string.correo), correo)
        escribir(texto(R.string.contrasena), contrasena)
        tocar(texto(R.string.iniciar_sesion))
    }

    /** Desde una pestaña con la barra inferior y con sesión iniciada: abre el formulario de reporte en el paso 1. */
    protected fun abrirReporte() {
        tocar(texto(R.string.cd_reportar_problema))
        esperarTexto(texto(R.string.foto_titulo))
    }

    /**
     * Recorre los pasos 1 y 2 del reporte ya abierto (foto de la galería y [categoria]; el punto del centro del mapa y
     * [descripcion]) hasta el paso 3, «Revisar y enviar», sin enviar.
     */
    protected fun hastaRevisar(categoria: String, descripcion: String) {
        elegirFotoDeGaleria()
        esperar(hasContentDescription(texto(R.string.foto_cd, 1)))
        tocar(categoria)
        tocar(texto(R.string.continuar))

        // Sin permiso de ubicación, el punto es el centro del mapa: el de la zona piloto.
        esperarTexto(texto(R.string.ubicacion_dentro))
        escribir(texto(R.string.descripcion), descripcion)
        tocar(texto(R.string.continuar))
        esperarTexto(texto(R.string.revisar_titulo))
    }

    /** [hastaRevisar] y «Enviar reporte»: el reporte entra a la cola. */
    protected fun completarReporte(categoria: String, descripcion: String) {
        hastaRevisar(categoria, descripcion)
        tocar(texto(R.string.revisar_enviar))
    }

    /**
     * Toca el botón [texto] de la hoja inferior cuyo título es [tituloHoja]. Detrás de la hoja sigue la pantalla, que
     * puede tener un botón con el mismo nombre («Apoyar»).
     */
    protected fun tocarEnHoja(tituloHoja: String, texto: String) {
        val tocable = hasText(texto) and hasClickAction() and hasAnySibling(hasText(tituloHoja))
        esperar(tocable)
        compose.onNode(tocable).visible().performClick()
    }

    /**
     * Elige una foto de la galería en el paso 1 del reporte. Robolectric no tiene selector de fotos: se toca el botón,
     * se toma el pedido que la app lanzó y se le responde con [uri], como haría el sistema. El [MundoDemo.fotos]
     * la «guarda» sin decodificarla.
     */
    protected fun elegirFotoDeGaleria(uri: Uri = Uri.parse("content://media/external/images/media/1")) {
        elegirFotosDeGaleria(texto(R.string.foto_galeria), listOf(uri))
    }

    /** Como [elegirFotoDeGaleria], tocando [boton] y eligiendo varias [uris] a la vez (`ClipData`, como el sistema). */
    protected fun elegirFotosDeGaleria(boton: String, uris: List<Uri>) {
        tocar(boton)
        compose.waitForIdle()
        val resultado = Intent().apply {
            data = uris.first()
            clipData = ClipData.newRawUri(null, uris.first()).also { clip -> uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) } }
        }
        checkNotNull(escenario) { "Primero arrancarApp()" }.onActivity { actividad ->
            val sombra = shadowOf(actividad)
            val pedido = checkNotNull(sombra.nextStartedActivityForResult) { "La app no abrió el selector de fotos" }
            sombra.receiveResult(pedido.intent, Activity.RESULT_OK, resultado)
        }
    }

    private companion object {
        const val ESPERA_MS = 10_000L
    }
}
