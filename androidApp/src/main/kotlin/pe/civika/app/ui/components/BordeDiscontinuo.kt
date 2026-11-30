package pe.civika.app.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Borde discontinuo (Compose no lo trae en `BorderStroke`). Lo usa la tarjeta «Pendiente de envío»: lo que aún no
 * llegó al servidor se distingue por la forma, no por el color.
 */
fun Modifier.bordeDiscontinuo(color: Color, radio: Dp = 12.dp, grosor: Dp = 2.dp): Modifier = drawBehind {
    val ancho = grosor.toPx()
    drawRoundRect(
        color = color,
        topLeft = Offset(ancho / 2, ancho / 2),
        size = Size(size.width - ancho, size.height - ancho),
        cornerRadius = CornerRadius(radio.toPx()),
        style = Stroke(width = ancho, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
    )
}
