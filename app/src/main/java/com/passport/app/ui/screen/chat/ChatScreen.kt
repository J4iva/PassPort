package com.passport.app.ui.screen.chat

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.passport.app.ui.ascii.AsciiTextField

/**
 * Lane CHAT (stateless), con el MISMO flujo que VOZ: un input HÉROE centrado (detalle `· · ·` +
 * campo `> cuéntame`, eco de la bola). Al enviar, AppRoot dispara `FlowController.submitChat`
 * (interpretando → resumen); CHAT NO guarda historial de conversación. El teclado (IME) lo gestiona
 * `safeDrawingPadding` en AppRoot → el input centrado queda por encima del teclado.
 */
@Composable
fun ChatScreen(
    input: String,
    onInput: (String) -> Unit,
    onSend: () -> Unit,
    active: Boolean = true, // false mientras corre el flujo → el campo se desactiva y cierra el teclado
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize().padding(16.dp)) {
        // Detalle `· · ·` sobre el input: late suave (eco de la bola de VOZ).
        val pulseT = rememberInfiniteTransition(label = "dots")
        val pulse by pulseT.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Reverse),
            label = "dotsAlpha",
        )
        Text(
            "·    ·    ·",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .align(BiasAlignment(0f, -0.16f))
                .alpha(pulse)
                .clearAndSetSemantics {},
        )

        AsciiTextField(
            value = input,
            onValueChange = onInput,
            onSend = onSend, // al enviar arranca el flujo; al pasar a `active=false` el campo cierra el teclado
            placeholder = "cuéntame",
            label = "Mensaje para passport",
            enabled = active,
            modifier = Modifier.align(Alignment.Center).fillMaxWidth(),
        )
    }
}
