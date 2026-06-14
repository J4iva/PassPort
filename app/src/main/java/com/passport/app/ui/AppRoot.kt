package com.passport.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.passport.app.ui.ascii.AsciiRule
import com.passport.app.ui.screen.audio.AudioScreen
import com.passport.app.ui.screen.chat.ChatScreen
import com.passport.app.ui.screen.flow.SuccessFlash
import com.passport.app.ui.screen.manual.ManualScreen
import com.passport.app.ui.screen.flow.SummaryScreen
import com.passport.app.ui.screen.flow.ThinkingScreen
import com.passport.app.ui.screen.flow.TransitionScreen
import com.passport.app.ui.screen.settings.SettingsScreen
import com.passport.app.ui.state.AppPhase
import com.passport.app.ui.state.ChatController
import com.passport.app.ui.state.FlowController
import com.passport.app.ui.theme.BrandWordmark
import com.passport.app.ui.theme.ThemeMode

/**
 * Cáscara raíz: el pager (ajustes·audio·chat·manual) como capa base y, encima, el OVERLAY de fases
 * del flujo (Thinking → Transición → Resumen → Done/Retry) vía [AnimatedContent]. Durante el flujo
 * el pager queda compuesto pero bloqueado e invisible a TalkBack (`clearAndSetSemantics`).
 *
 * El modo de apariencia ([themeMode]/[onThemeMode]) viaja desde `MainActivity` hasta AJUSTES.
 *
 * TODO(welcome) Fase 6.x: montar aquí —encima del pager, como otra capa del [Box]— la guía de
 * BIENVENIDA del primer arranque, gateada en `AppPrefs.onboardingDone` (false → mostrar welcome
 * que da de alta repo + sesión y al terminar pone el flag a true). AJUSTES queda como la superficie
 * para editar/modificar después lo que el welcome configuró por primera vez.
 */
@Composable
fun AppRoot(
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
) {
    Surface(Modifier.fillMaxSize()) {
        val pager = rememberPagerState(initialPage = Page.AUDIO.ordinal) { Page.entries.size }
        var recording by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        val chat = remember { ChatController() }
        val flow = remember { FlowController(scope) }
        val browsing = flow.browsing
        val keyboard = LocalSoftwareKeyboardController.current

        // Al arrancar un flujo (overlay sobre el pager), oculta el teclado. El campo de CHAT además se
        // desactiva (`active=browsing`), que es lo que de verdad cierra la sesión de IME.
        LaunchedEffect(browsing) {
            if (!browsing) keyboard?.hide()
        }

        Box(Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .then(if (browsing) Modifier else Modifier.clearAndSetSemantics {}),
            ) {
                BrandWordmark(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 10.dp))
                AsciiRule(Modifier.padding(horizontal = 24.dp))
                HorizontalPager(
                    state = pager,
                    userScrollEnabled = browsing && !recording,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                ) { index ->
                    when (Page.entries[index]) {
                        Page.SETTINGS -> SettingsScreen(themeMode = themeMode, onThemeMode = onThemeMode)
                        Page.AUDIO -> AudioScreen(
                            recording = recording,
                            onHoldStart = { recording = true },
                            onHoldRelease = { recording = false; flow.submitAudio() },
                        )
                        Page.CHAT -> ChatScreen(
                            input = chat.input,
                            onInput = chat::onInput,
                            onSend = { if (chat.input.isNotBlank()) { flow.submitChat(); chat.clear() } },
                            active = browsing,
                        )
                        Page.MANUAL -> ManualScreen()
                    }
                }
                AsciiRule(Modifier.padding(horizontal = 24.dp))
                PagerHint(current = pager.currentPage, modifier = Modifier.padding(vertical = 12.dp))
            }

            AnimatedContent(
                targetState = flow.phase,
                contentKey = { it::class },
                label = "phase",
                modifier = Modifier.fillMaxSize(),
            ) { phase ->
                when (phase) {
                    is AppPhase.Browsing -> Box(Modifier.fillMaxSize())
                    is AppPhase.Thinking -> FlowSurface { ThinkingScreen(onCancel = flow::cancel) }
                    is AppPhase.Applying -> FlowSurface { ThinkingScreen(label = "CREANDO") }
                    is AppPhase.Transitioning -> FlowSurface { TransitionScreen(onDone = flow::onTransitionDone) }
                    is AppPhase.Summary -> FlowSurface {
                        SummaryScreen(phase.draft, flow::editDraft, flow::confirm, flow::reject)
                    }
                    is AppPhase.Done -> FlowSurface { SuccessFlash() }
                    is AppPhase.Error -> Box(Modifier.fillMaxSize())
                }
            }
        }
    }
}

@Composable
private fun FlowSurface(content: @Composable () -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().safeDrawingPadding()) { content() }
    }
}

/** Indicador de página: la activa en tinta plena, las demás en gris (foco por peso, sin color). */
@Composable
private fun PagerHint(current: Int, modifier: Modifier = Modifier) {
    val labels = listOf("AJUSTES", "VOZ", "CHAT", "MANUAL")
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
    ) {
        labels.forEachIndexed { i, label ->
            val active = i == current
            Text(
                text = if (active) "·$label·" else label,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp),
            )
        }
    }
}
