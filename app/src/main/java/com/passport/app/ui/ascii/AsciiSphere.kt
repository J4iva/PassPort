package com.passport.app.ui.ascii

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.util.lerp
import kotlin.math.abs
import kotlin.math.sqrt

// === Rejilla precomputada (una sola vez) =====================================================
// La esfera y la onda comparten ESTA rejilla: por eso la onda puede "nacer donde el relleno se
// vacía". Glifos MACIZOS (sin ░▒▓). base = índice de rampa por iluminación Lambertian; -1 = fuera.
// dist = distancia normalizada al centro (0 centro .. 1 borde), para disolver de dentro afuera.
// Resolución ALTA = más definición (más caracteres). Decisión del usuario: la bola y los objetos
// futuros deben tener más densidad de caracteres para un degradado/forma más fino.
internal const val SPHERE_COLS = 71
private const val W = SPHERE_COLS
private const val H = 43
private const val CENTER_ROW = (H - 1) / 2      // 21
private const val CENTER_COL = (W - 1) / 2      // 35
private const val WAVE_HALF = 6                 // semialtura (filas) de la banda de onda

private val RAMP = Ascii.RAMP.toCharArray()     // " .·:-=+*#%@█"

private class Fields(val base: IntArray, val dist: FloatArray)

private val FIELDS: Fields = run {
    val base = IntArray(W * H)
    val dist = FloatArray(W * H)
    val lx = -0.5; val ly = -0.55; val lz = 0.67
    val ll = sqrt(lx * lx + ly * ly + lz * lz)
    val cx = (W - 1) / 2.0; val cy = (H - 1) / 2.0
    val maxIdx = RAMP.size - 1
    for (r in 0 until H) for (c in 0 until W) {
        val i = r * W + c
        val x = (c - cx) / cx
        val y = ((r - cy) / cy) * 1.04
        val d2 = x * x + y * y
        if (d2 > 1.0) { base[i] = -1; dist[i] = 1f; continue }
        val z = sqrt((1.0 - d2).coerceAtLeast(0.0))
        val ndotl = ((x * lx + y * ly + z * lz) / ll).coerceIn(0.0, 1.0)
        var b = 0.30 + 0.70 * ndotl
        if (d2 > 0.80) b = maxOf(b, 0.34)
        base[i] = (b * maxIdx).toInt().coerceIn(2, maxIdx)
        dist[i] = sqrt(d2).toFloat()
    }
    Fields(base, dist)
}

private fun glyphFor(r: Int, c: Int, hold: Float, amp: FloatArray): Char {
    val i = r * W + c
    val base = FIELDS.base[i]
    if (base < 0) return ' '
    val d = FIELDS.dist[i]
    // Onda: dentro de la banda central, revelada por radio desde el centro (emana al mantener).
    val rowOff = abs(r - CENTER_ROW)
    val colN = abs(c - CENTER_COL).toFloat() / CENTER_COL
    // Onda en el hueco: revelada por radio (emana del centro) y CRECIENDO con hold (sin "pop").
    // Onda "núcleo con halo": brillante en la LÍNEA CENTRAL y desvaneciéndose hacia los bordes; el
    // grosor del halo y el brillo crecen con el volumen. Nunca un bloque macizo: el tope es '@' y solo
    // el centro lo alcanza, así que aunque varias columnas estén fuertes queda una línea brillante con
    // halo, no un rectángulo sólido. Revelada por radio (emana del centro) y creciendo con `hold`.
    if (hold > 0.10f && rowOff <= WAVE_HALF && colN <= hold) {
        val grow = ((hold - 0.10f) / 0.30f).coerceIn(0f, 1f)
        // Suavizado espacial (3 taps) → línea de onda continua, sin saltos bruscos entre columnas.
        val aRaw = if (c in 1 until W - 1) (amp[c - 1] + 2f * amp[c] + amp[c + 1]) * 0.25f else amp[c]
        val a = aRaw.coerceIn(0f, 1f) * grow
        val maxIdx = 2f + a * 8f                        // brillo del núcleo según volumen (·..@)
        val vert = 1f - rowOff.toFloat() / WAVE_HALF    // 1 en el centro .. 0 en el borde de la banda
        val idx = (maxIdx * vert).toInt()
        return if (idx < 2) ' ' else RAMP[idx.coerceIn(2, 10)]
    }
    // Relleno: al grabar se mezcla hacia un perfil RADIAL simétrico (rim por distancia) → el hueco
    // queda simétrico (no media luna); el lado iluminado no sobrevive más que el resto.
    val ring = if (d <= 0.58f) 0f else ((d - 0.58f) / 0.42f) * 8f
    val eff = base * (1f - hold) + ring * hold
    if (eff <= 1.5f) return ' '
    return RAMP[(eff + 0.5f).toInt().coerceIn(1, RAMP.size - 1)]
}

/**
 * Esfera héroe en un único [Canvas]: en reposo es una bola 3D que respira (escala GPU); al mantener
 * (`hold` 0→1) el relleno se **disuelve desde el centro** y en el hueco se **construye la onda**
 * `▁▂▄▆█` (que comparte rejilla con la bola). El redibujo per-frame se dispara leyendo `hold()` y
 * `frameTick()` (snapshot State) DENTRO del `draw`; `amplitude` se muta in situ (cero allocs).
 * Decorativa → la accesibilidad la pone el contenedor (botón) en [com.passport.app.ui.screen.audio].
 */
@Composable
fun AsciiSphere(
    hold: () -> Float,
    amplitude: FloatArray,
    frameTick: () -> Int,
    modifier: Modifier = Modifier,
) {
    val inkArgb = MaterialTheme.colorScheme.onBackground.toArgb()
    val paint = remember { android.graphics.Paint().apply { isAntiAlias = true; typeface = android.graphics.Typeface.MONOSPACE } }
    // Paint en NEGRITA solo para la onda → contrasta con la bola (peso normal). Mono bold conserva el
    // mismo avance, así que la rejilla no se descuadra.
    val boldPaint = remember {
        android.graphics.Paint().apply {
            isAntiAlias = true
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD)
            // Negrita sintética (trazo) ADEMÁS del peso bold: engorda TODO glifo de la onda por igual
            // (incluidos los puntos finos del halo), para que la negrita se note a este tamaño.
            style = android.graphics.Paint.Style.FILL_AND_STROKE
        }
    }
    val tmp = remember { CharArray(1) }

    val breatheT = rememberInfiniteTransition(label = "breathe")
    val breathe by breatheT.animateFloat(
        initialValue = 1f,
        targetValue = 1.035f,
        animationSpec = infiniteRepeatable(tween(2800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breatheScale",
    )

    Canvas(
        modifier.graphicsLayer {
            // La respiración se atenúa al grabar (hold→1 manda la expansión). Un solo graphicsLayer.
            val s = lerp(breathe, 1f, hold()) * lerp(1f, 1.18f, hold())
            scaleX = s
            scaleY = s
        },
    ) {
        val h = hold()
        frameTick() // registra la lectura → invalida dibujo cada frame de grabación
        paint.color = inkArgb
        boldPaint.color = inkArgb
        val cellW = size.width / W
        val cellH = size.height / H
        paint.textSize = cellH * 0.96f
        boldPaint.textSize = cellH * 0.96f
        boldPaint.strokeWidth = cellH * 0.07f // grosor del trazo (escala con la celda)
        val charW = paint.measureText("█")
        val fm = paint.fontMetrics
        val glyphH = fm.descent - fm.ascent
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            for (r in 0 until H) {
                val rowOff = abs(r - CENTER_ROW)
                for (c in 0 until W) {
                    val ch = glyphFor(r, c, h, amplitude)
                    if (ch == ' ') continue
                    // Celda de la onda (banda central revelada) → negrita; el resto (bola) → normal.
                    val colN = abs(c - CENTER_COL).toFloat() / CENTER_COL
                    val p = if (h > 0.10f && rowOff <= WAVE_HALF && colN <= h) boldPaint else paint
                    tmp[0] = ch
                    val x = c * cellW + (cellW - charW) / 2f
                    val y = r * cellH + (cellH - glyphH) / 2f - fm.ascent
                    native.drawText(tmp, 0, 1, x, y, p)
                }
            }
        }
    }
}
