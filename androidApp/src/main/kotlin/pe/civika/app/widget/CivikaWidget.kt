package pe.civika.app.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.Button
import androidx.glance.ButtonDefaults
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import pe.civika.app.MainActivity
import pe.civika.app.R
import pe.civika.app.device.Notificador
import pe.civika.app.ui.components.formatearFecha
import pe.civika.app.ui.theme.ColoresClaro
import pe.civika.app.ui.theme.ColoresOscuro
import pe.civika.app.ui.theme.EsquemaClaro
import pe.civika.app.ui.theme.EsquemaOscuro
import pe.civika.shared.domain.EstadoEnvio
import pe.civika.shared.domain.EstadoWidget
import pe.civika.shared.domain.SituacionReporte

/**
 * Widget de la pantalla de inicio (ADR-25): el último reporte del ciudadano y el botón «Reportar», que abre el
 * reporte en el paso de la foto. Qué se muestra lo decide `estadoDelWidget` en `shared`.
 */
class CivikaWidget : GlanceAppWidget(), KoinComponent {

    // Con el tamaño exacto, el contenido se acomoda cuando el widget se achica (ver Contenido).
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val estado = get<LectorEstadoWidget>().leer()
        provideContent { Contenido(estado) }
    }
}

/** El sistema lo despierta al poner el widget y cada `updatePeriodMillis` (30 min, el mínimo). */
class CivikaWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CivikaWidget()
}

/** Por debajo de este alto el widget usa su forma compacta. */
private val ALTO_COMPLETO = 190.dp

// Estilos de texto: labelMedium (12/700), labelLarge (14/700), bodyMedium (14/400) y titleMedium (16/700).
// Los colores del tema de la app (docs/diseno/direccion-visual.md), en su versión clara y oscura.
private val Superficie = ColorProvider(day = EsquemaClaro.surface, night = EsquemaOscuro.surface)
private val Tinta = ColorProvider(day = EsquemaClaro.onSurface, night = EsquemaOscuro.onSurface)
private val TintaSuave = ColorProvider(day = ColoresClaro.tintaSuave, night = ColoresOscuro.tintaSuave)
private val Primario = ColorProvider(day = EsquemaClaro.primary, night = EsquemaOscuro.primary)
private val SobrePrimario = ColorProvider(day = EsquemaClaro.onPrimary, night = EsquemaOscuro.onPrimary)

@Composable
private fun Contenido(estado: EstadoWidget) {
    val contexto = LocalContext.current
    // En el alto mínimo el título va en una línea y sin fecha: así el estado nunca queda fuera.
    val compacto = LocalSize.current.height < ALTO_COMPLETO
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(Superficie)
            .cornerRadius(12.dp)
            .padding(12.dp),
    ) {
        Column(modifier = GlanceModifier.fillMaxWidth().defaultWeight().clickable(actionStartActivity(abrirApp(contexto, estado)))) {
            Text(
                contexto.getString(R.string.widget_encabezado),
                style = TextStyle(color = TintaSuave, fontSize = 12.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
            Spacer(GlanceModifier.height(4.dp))
            when (estado) {
                EstadoWidget.InvitarAIngresar -> Mensaje(contexto.getString(R.string.widget_invitar))
                EstadoWidget.SinReportes -> Mensaje(contexto.getString(R.string.widget_sin_reportes))
                EstadoWidget.NoDisponible -> Mensaje(contexto.getString(R.string.widget_no_disponible))
                is EstadoWidget.UltimoReporte -> Ultimo(contexto, estado, compacto)
            }
        }
        Spacer(GlanceModifier.height(8.dp))
        // Sin sesión, la misma acción lleva a iniciar sesión, igual que el botón «Reportar» de la app.
        val texto = contexto.getString(if (estado == EstadoWidget.InvitarAIngresar) R.string.iniciar_sesion else R.string.nav_reportar)
        // 56 dp como el botón principal de la app; 48 dp en el alto mínimo (área táctil de 48 dp o más, RNF-07).
        Button(
            text = texto,
            onClick = actionStartActivity(MainActivity.intentReportar(contexto)),
            modifier = GlanceModifier.fillMaxWidth().height(if (compacto) 48.dp else 56.dp),
            colors = ButtonDefaults.buttonColors(backgroundColor = Primario, contentColor = SobrePrimario),
            style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold),
            maxLines = 1,
        )
    }
}

@Composable
private fun Mensaje(texto: String) {
    Text(texto, style = TextStyle(color = Tinta, fontSize = 14.sp), maxLines = 3)
}

@Composable
private fun Ultimo(contexto: Context, ultimo: EstadoWidget.UltimoReporte, compacto: Boolean) {
    val (situacion, color) = when (val s = ultimo.situacion) {
        is SituacionReporte.EnServidor -> {
            val familia = s.estado.familia
            s.estado.etiqueta to ColorProvider(day = ColoresClaro.estado(familia).texto, night = ColoresOscuro.estado(familia).texto)
        }
        is SituacionReporte.EnCola -> contexto.getString(textoEnvio(s.envio)) to TintaSuave
    }
    Text(ultimo.titulo, style = TextStyle(color = Tinta, fontSize = 16.sp, fontWeight = FontWeight.Bold), maxLines = if (compacto) 1 else 2)
    // El estado va en palabras («Estado: En atención»); el color solo lo acompaña (RNF-07).
    Text(
        contexto.getString(R.string.cd_estado, situacion),
        style = TextStyle(color = color, fontSize = 14.sp, fontWeight = FontWeight.Bold),
        maxLines = 1,
    )
    if (compacto) return
    ultimo.fecha?.let { fecha ->
        Text(
            contexto.getString(R.string.widget_reportado_el, formatearFecha(fecha)),
            style = TextStyle(color = TintaSuave, fontSize = 12.sp, fontWeight = FontWeight.Bold),
            maxLines = 1,
        )
    }
}

private fun textoEnvio(envio: EstadoEnvio): Int = when (envio) {
    EstadoEnvio.PENDIENTE -> R.string.envio_pendiente
    EstadoEnvio.ENVIANDO -> R.string.envio_enviando
    EstadoEnvio.ERROR -> R.string.envio_error
    EstadoEnvio.ENVIADO -> R.string.envio_enviado
}

/** Tocar el reporte abre su detalle si ya está en el servidor (como un push); si no, la app. */
private fun abrirApp(contexto: Context, estado: EstadoWidget): Intent {
    val incidenteId = (estado as? EstadoWidget.UltimoReporte)?.incidenteId
    return Intent(contexto, MainActivity::class.java).apply {
        // Igual que el aviso push: con la app ya abierta, llega a onNewIntent y abre el detalle.
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        if (incidenteId != null) putExtra(Notificador.EXTRA_INCIDENTE_ID, incidenteId)
    }
}
