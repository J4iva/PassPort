package com.passport.app.ui.ascii

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.sqrt

/**
 * Par rechazar/crear con la MISMA técnica que la bola de VOZ ([AsciiSphere]): un [Canvas] que
 * rasteriza las líneas de una CRUZ y un TICK en una rejilla densa de caracteres pequeños, sombreados
 * con la rampa de tinta `.·:-=+*#%@█` (núcleo macizo → borde tenue). Cada glifo es accionable ≥48 dp;
 * el arte es decorativo (silenciado) y la acción/etiqueta van en el contenedor. Cruz (rechazar) a la
 * izquierda, tick (crear) a la derecha.
 */
private val RAMP = Ascii.RAMP.toCharArray() // " .·:-=+*#%@█"
private const val GW = 18 // columnas de la rejilla (ancho > alto: compensa la caja estrecha de la mono)
private const val GH = 11 // filas

@Composable
fun AsciiTickCross(
    onTick: () -> Unit,
    onCross: () -> Unit,
    modifier: Modifier = Modifier,
    tickLabel: String = "crear",
    crossLabel: String = "rechazar",
) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlyphButton(isTick = false, cd = crossLabel, onClick = onCross)
        GlyphButton(isTick = true, cd = tickLabel, onClick = onTick)
    }
}

@Composable
private fun RowScope.GlyphButton(isTick: Boolean, cd: String, onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onBackground.toArgb()
    val paint = remember { android.graphics.Paint().apply { isAntiAlias = true; typeface = android.graphics.Typeface.MONOSPACE } }
    val tmp = remember { CharArray(1) }
    val scope = rememberCoroutineScope()
    val scale = remember { Animatable(1f) }
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable(onClickLabel = cd, role = Role.Button) {
                // Animación al pulsar (estética de la app: escala, como la respiración de la bola):
                // el glifo da un "latido" y al terminar dispara la acción (crear/rechazar).
                scope.launch {
                    scale.animateTo(1.35f, tween(110, easing = FastOutSlowInEasing))
                    scale.animateTo(1f, tween(160, easing = FastOutSlowInEasing))
                    onClick()
                }
            }
            .semantics { contentDescription = cd }
            .padding(14.dp),
    ) {
        Canvas(
            Modifier
                .size(64.dp)
                .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
                .clearAndSetSemantics {},
        ) {
            val cellW = size.width / GW
            val cellH = size.height / GH
            paint.color = ink
            paint.textSize = cellH * 1.05f
            val charW = paint.measureText("█")
            val fm = paint.fontMetrics
            val glyphH = fm.descent - fm.ascent
            val half = size.minDimension * 0.10f // semianchura del trazo (px)
            val segs = if (isTick) tickSegs(size) else crossSegs(size)
            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas
                for (r in 0 until GH) {
                    for (c in 0 until GW) {
                        val px = c * cellW + cellW / 2f
                        val py = r * cellH + cellH / 2f
                        var d = Float.MAX_VALUE
                        var i = 0
                        while (i < segs.size) {
                            d = minOf(d, distToSeg(px, py, segs[i], segs[i + 1], segs[i + 2], segs[i + 3]))
                            i += 4
                        }
                        if (d > half) continue
                        val t = 1f - d / half // 1 en el eje del trazo, 0 en el borde
                        if (t < 0.34f) continue // recorta el fleco tenue exterior (los "puntos" sueltos)
                        val idx = (t * (RAMP.size - 1)).toInt().coerceIn(1, RAMP.size - 1)
                        tmp[0] = RAMP[idx]
                        val x = c * cellW + (cellW - charW) / 2f
                        val y = r * cellH + (cellH - glyphH) / 2f - fm.ascent
                        native.drawText(tmp, 0, 1, x, y, paint)
                    }
                }
            }
        }
    }
}

// Segmentos en píxeles (x0,y0,x1,y1, …). Cruz = dos diagonales; tick = polilínea del check.
private fun crossSegs(s: Size): FloatArray {
    val m = 0.24f
    val w = s.width
    val h = s.height
    return floatArrayOf(
        m * w, m * h, (1 - m) * w, (1 - m) * h,
        (1 - m) * w, m * h, m * w, (1 - m) * h,
    )
}

private fun tickSegs(s: Size): FloatArray {
    val w = s.width
    val h = s.height
    return floatArrayOf(
        0.20f * w, 0.52f * h, 0.42f * w, 0.74f * h, // brazo corto: izq → vértice
        0.42f * w, 0.74f * h, 0.82f * w, 0.26f * h, // brazo largo: vértice → arriba-dcha
    )
}

private fun distToSeg(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
    val dx = bx - ax
    val dy = by - ay
    val len2 = dx * dx + dy * dy
    val t = if (len2 == 0f) 0f else (((px - ax) * dx + (py - ay) * dy) / len2).coerceIn(0f, 1f)
    val cx = ax + t * dx
    val cy = ay + t * dy
    val ex = px - cx
    val ey = py - cy
    return sqrt(ex * ex + ey * ey)
}
