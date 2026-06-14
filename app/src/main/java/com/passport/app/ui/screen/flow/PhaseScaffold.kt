package com.passport.app.ui.screen.flow

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.passport.app.ui.ascii.Ascii
import com.passport.app.ui.ascii.AsciiThinkingWave
import com.passport.app.ui.theme.UppercaseLabel
import kotlinx.coroutines.delay

/**
 * "Interpretando" / "creando": etiqueta de estado + mini-onda; se anuncia una vez por live-region.
 * Si se pasa [onCancel] (solo en INTERPRETANDO), muestra un "cancelar" que aborta la interpretación.
 */
@Composable
fun ThinkingScreen(label: String = "INTERPRETANDO", onCancel: (() -> Unit)? = null) {
    Box(
        Modifier.fillMaxSize().semantics {
            liveRegion = LiveRegionMode.Polite
            contentDescription = if (label == "INTERPRETANDO") "Interpretando" else "Creando"
        },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            UppercaseLabel(label, color = MaterialTheme.colorScheme.onBackground)
            Spacer(Modifier.height(14.dp))
            AsciiThinkingWave()
            if (onCancel != null) {
                Spacer(Modifier.height(28.dp))
                Text(
                    "cancelar",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null, // sin caja de foco/ripple (estética minimalista)
                            onClickLabel = "Cancelar",
                            role = Role.Button,
                            onClick = onCancel,
                        )
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }
}

/** Transición a Resumen. 7b: AsciiTransitionOverlay (Canvas de disolución). 7a: breve y silenciosa. */
@Composable
fun TransitionScreen(onDone: () -> Unit) {
    LaunchedEffect(Unit) {
        delay(420)
        onDone()
    }
    Box(Modifier.fillMaxSize().clearAndSetSemantics {})
}

@Composable
fun SuccessFlash() {
    Box(
        Modifier.fillMaxSize().semantics {
            liveRegion = LiveRegionMode.Polite
            contentDescription = "Creado"
        },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(Ascii.TICK, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
            Spacer(Modifier.height(8.dp))
            UppercaseLabel("CREADO")
        }
    }
}
