package pe.civika.app.feature.mapa

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorNode
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.toPath
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import pe.civika.app.ui.components.dibujarSenal
import pe.civika.app.ui.components.iconoDeCategoria
import pe.civika.app.ui.theme.CivikaColores
import pe.civika.shared.domain.Familia

/** Categorías con ícono propio en el mapa: las siete del piloto (ADR-26). Cualquier otra se dibuja con el de «vial». */
val CATEGORIAS_CON_ICONO = listOf("vial", "residuos", "accesibilidad", "alumbrado", "parques", "agua", "senalizacion")

fun categoriaDeMarcador(serviceCode: String): String = if (serviceCode in CATEGORIAS_CON_ICONO) serviceCode else "vial"

/** Lado en dp de la burbuja de un grupo de marcadores, según cuántos agrupa (antes 36, 44 o 56 dp de diámetro). */
fun ladoGrupoDp(cantidad: Int): Float = when {
    cantidad < 10 -> 40f
    cantidad < 50 -> 48f
    else -> 56f
}

/** Texto del grupo: el número tal cual, o «1,2k» a partir de mil para que quepa en la burbuja. */
fun textoGrupo(cantidad: Int): String =
    if (cantidad < 1000) cantidad.toString() else "${cantidad / 1000}k"

/**
 * Marcador del mapa: la señal de la familia de estado (triángulo, rombo, círculo o cuadrado) con el ícono de la
 * categoría dentro. Se dibuja como bitmap para convertirlo en `BitmapDescriptor` de Google Maps. El lado por defecto
 * es de 48 dp: el área de toque de un marcador es su imagen (RNF-07).
 */
fun crearMarcador(familia: Familia, categoria: String, colores: CivikaColores, densidad: Density, ladoDp: Float = 48f): Bitmap {
    val lado = (ladoDp * densidad.density).toInt().coerceAtLeast(1)
    val imagen = ImageBitmap(lado, lado)
    val lienzo = Canvas(imagen)
    val color = colores.estado(familia)
    val tamano = Size(lado.toFloat(), lado.toFloat())

    CanvasDrawScope().draw(densidad, LayoutDirection.Ltr, lienzo, tamano) {
        dibujarSenal(familia, color.relleno, color.contorno, grosorContorno = 2f * densidad.density)
    }

    val icono = iconoDeCategoria(categoria)
    val trazos = icono.trazos()
    val ladoIcono = lado * if (familia == Familia.ABIERTO) 0.42f else 0.52f
    val escala = ladoIcono / icono.viewportWidth
    val origenX = (lado - ladoIcono) / 2f
    // El triángulo tiene más cuerpo abajo: el ícono baja un poco para quedar en su centro visual.
    val origenY = (lado - ladoIcono) / 2f + if (familia == Familia.ABIERTO) lado * 0.08f else 0f
    val pincel = Paint().apply {
        this.color = color.icono
        style = PaintingStyle.Fill
        isAntiAlias = true
    }
    lienzo.save()
    lienzo.translate(origenX, origenY)
    lienzo.scale(escala, escala)
    trazos.forEach { lienzo.drawPath(it, pincel) }
    lienzo.restore()
    return imagen.asAndroidBitmap()
}

private fun ImageVector.trazos(): List<Path> {
    val trazos = mutableListOf<Path>()
    fun visitar(nodo: VectorNode) {
        when (nodo) {
            is VectorGroup -> nodo.forEach { visitar(it) }
            is VectorPath -> trazos += nodo.pathData.toPath().also { it.fillType = nodo.pathFillType }
        }
    }
    visitar(root)
    return trazos
}

/** Burbuja de un grupo de marcadores: círculo verde andino con el conteo dentro (el número es el texto del grupo). */
fun crearGrupo(cantidad: Int, colores: CivikaColores, densidad: Density): Bitmap {
    val lado = (ladoGrupoDp(cantidad) * densidad.density).toInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(lado, lado, Bitmap.Config.ARGB_8888)
    val lienzo = android.graphics.Canvas(bitmap)
    val colorTexto = if (colores.esOscuro) Color(0xFF0F2A1D) else Color.White
    val grosor = 2f * densidad.density
    val relleno = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = colores.verdeAndino.toArgb() }
    val borde = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = colorTexto.toArgb()
        style = android.graphics.Paint.Style.STROKE
        strokeWidth = grosor
    }
    val radio = lado / 2f
    lienzo.drawCircle(radio, radio, radio - grosor, relleno)
    lienzo.drawCircle(radio, radio, radio - grosor, borde)
    val texto = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = colorTexto.toArgb()
        textAlign = android.graphics.Paint.Align.CENTER
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        textSize = 14f * densidad.density
    }
    lienzo.drawText(textoGrupo(cantidad), radio, radio - (texto.ascent() + texto.descent()) / 2f, texto)
    return bitmap
}

/** Punto de «mi ubicación»: círculo verde andino con borde blanco. */
fun crearPuntoYo(colores: CivikaColores, densidad: Density): Bitmap {
    val lado = (24f * densidad.density).toInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(lado, lado, Bitmap.Config.ARGB_8888)
    val lienzo = android.graphics.Canvas(bitmap)
    val borde = 3f * densidad.density
    val radio = lado / 2f
    lienzo.drawCircle(radio, radio, radio, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = Color.White.toArgb() })
    lienzo.drawCircle(radio, radio, radio - borde, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = colores.verdeAndino.toArgb() })
    return bitmap
}
