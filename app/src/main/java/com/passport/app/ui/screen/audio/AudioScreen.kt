package com.passport.app.ui.screen.audio

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.passport.app.ui.ascii.AsciiSphere
import com.passport.app.ui.ascii.SPHERE_COLS
import com.passport.app.ui.state.FakeAmplitude
import com.passport.app.ui.theme.UppercaseLabel

// La onda comparte rejilla con la esfera → una barra por columna (fuente única del ancho).
private const val WAVE_BARS = SPHERE_COLS

/**
 * Pantalla Audio. `recording` (la verdad) vive en [com.passport.app.ui.AppRoot] (para bloquear el
 * pager); aquí solo se animan los detalles de presentación. Mantener la esfera → `hold` 0→1: el
 * relleno se disuelve desde el centro y la onda se construye en el hueco (ver [AsciiSphere]);
 * cronómetro; al soltar revierte. El redibujo de la onda lo dispara `frameTick` leído en el draw.
 *
 * A11y: el contenedor es el nodo accionable (botón) con `onClick` TOGGLE (Grabar/Detener y enviar),
 * accesible por TalkBack sin el gesto físico de mantener; el arte interior es decorativo.
 */
@Composable
fun AudioScreen(
    recording: Boolean,
    onHoldStart: () -> Unit,
    onHoldRelease: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hold = remember { Animatable(0f) }
    val source = remember { FakeAmplitude(WAVE_BARS) }
    var frameTick by remember { mutableIntStateOf(0) }
    var elapsedMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(recording) {
        hold.animateTo(
            targetValue = if (recording) 1f else 0f,
            animationSpec = tween(if (recording) 240 else 300, easing = FastOutSlowInEasing),
        )
    }
    LaunchedEffect(recording) {
        if (recording) {
            var startNanos = 0L
            while (true) {
                withFrameNanos { t ->
                    if (startNanos == 0L) startNanos = t
                    elapsedMs = (t - startNanos) / 1_000_000L
                    source.advance()
                    frameTick++
                }
            }
        } else {
            elapsedMs = 0L
        }
    }
    val seconds by remember { derivedStateOf { (elapsedMs / 1000L).toInt() } }

    Box(modifier.fillMaxSize().padding(16.dp)) {
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(300.dp)
                .minimumInteractiveComponentSize()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            onHoldStart()
                            try {
                                tryAwaitRelease()
                            } finally {
                                onHoldRelease()
                            }
                        },
                    )
                }
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    stateDescription = if (recording) "Grabando" else "Detenido"
                    contentDescription = "Grabación de audio" // neutral: el verbo lo da onClick; el estado, stateDescription
                    liveRegion = LiveRegionMode.Polite
                    onClick(label = if (recording) "Detener y enviar" else "Grabar") {
                        if (recording) onHoldRelease() else onHoldStart()
                        true
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            AsciiSphere(
                hold = { hold.value },
                amplitude = source.current(),
                frameTick = { frameTick },
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Pista anclada abajo → la bola queda centrada de verdad. Sin rótulo superior: el estado
        // "grabando" se lee por el cronómetro + "SUELTA · ENVIAR" + la morfología de la bola/onda.
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (recording) {
                Text(
                    text = formatSeconds(seconds),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clearAndSetSemantics {},
                )
                Spacer(Modifier.height(6.dp))
            }
            UppercaseLabel(
                if (recording) "SUELTA · ENVIAR" else "MANTÉN",
                modifier = Modifier.clearAndSetSemantics {}, // pista del gesto físico; irrelevante para TalkBack
            )
        }
    }
}

private fun formatSeconds(total: Int): String {
    val m = total / 60
    val s = total % 60
    return "$m:" + s.toString().padStart(2, '0')
}
