package com.passport.app.ui.ascii

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import kotlin.math.sin

/**
 * Indicador "passport está pensando": una mini-onda de bloques `▁▂▃▄▅▆▇█` que late. Da MÁS
 * definición que tres puntos (reusa el vocabulario de la onda de AUDIO). Decorativa (silenciada).
 */
@Composable
fun AsciiThinkingWave(modifier: Modifier = Modifier, bars: Int = 11) {
    val t = rememberInfiniteTransition(label = "think")
    val phase by t.animateFloat(
        initialValue = 0f,
        targetValue = 6.2832f,
        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing)),
        label = "phase",
    )
    val blocks = Ascii.BLOCKS
    val text = buildString {
        for (i in 0 until bars) {
            val v = sin(phase + i * 0.6f) * 0.5f + 0.5f
            append(blocks[(v * (blocks.length - 1)).toInt().coerceIn(0, blocks.length - 1)])
        }
    }
    Text(
        text = text,
        color = MaterialTheme.colorScheme.onBackground,
        style = MaterialTheme.typography.bodyMedium,
        modifier = modifier.clearAndSetSemantics {},
    )
}
