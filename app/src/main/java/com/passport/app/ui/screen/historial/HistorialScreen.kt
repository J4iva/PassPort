package com.passport.app.ui.screen.historial

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.passport.app.ui.theme.UppercaseLabel

/**
 * Apartado **HISTORIAL** — EN ESPERA (no cableado al pager todavía).
 *
 * Futuro panel que listará lo ya creado (tareas · eventos · notas · sesiones) leyéndolo del repo;
 * hoy CHAT/VOZ no guardan historial (ver [com.passport.app.ui.state.ChatState]). Por ahora es un
 * marcador "en construcción" con la estética del sistema (mono, monocromo, mucho aire), SIN
 * animaciones a propósito (otro agente trabaja las animaciones; este apartado se mantiene estático
 * para no solaparnos).
 *
 * Cuando se active, conectar en `AppRoot.kt`:
 *   1. añadir `HISTORIAL` a [com.passport.app.ui.Page],
 *   2. una rama `Page.HISTORIAL -> HistorialScreen()` en el `when` del `HorizontalPager`,
 *   3. su etiqueta en `labels` de `PagerHint`.
 */
@Composable
fun HistorialScreen(modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            "· HISTORIAL ·",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        UppercaseLabel(
            "EN ESPERA",
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}
