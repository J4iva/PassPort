package com.passport.app.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.passport.app.AppPrefs
import com.passport.app.auth.AndroidKeystoreTokenStore
import com.passport.app.intent.IntentService
import com.passport.app.ui.ascii.AsciiRule
import com.passport.app.ui.ascii.SPHERE_COLS
import com.passport.app.ui.screen.audio.AudioScreen
import com.passport.app.ui.screen.chat.ChatScreen
import com.passport.app.ui.screen.flow.ErrorScreen
import com.passport.app.ui.screen.flow.SuccessFlash
import com.passport.app.ui.screen.manual.ManualScreen
import com.passport.app.ui.screen.flow.SummaryScreen
import com.passport.app.ui.screen.flow.ThinkingScreen
import com.passport.app.ui.screen.flow.TransitionScreen
import com.passport.app.ui.screen.historial.HistorialScreen
import com.passport.app.ui.screen.settings.SettingsScreen
import com.passport.app.ui.screen.welcome.WelcomeScreen
import com.passport.app.ui.state.AppPhase
import com.passport.app.ui.state.ChatController
import com.passport.app.ui.state.FlowController
import com.passport.app.ui.state.SRC_TRANSCRIBING
import com.passport.app.ui.theme.BrandWordmark
import com.passport.app.ui.theme.ThemeMode
import com.passport.app.voice.MicRecorder
import com.passport.app.voice.VoiceService

/**
 * Cáscara raíz: el pager (ajustes·historial·audio·chat·manual) como capa base y, encima, el OVERLAY de fases
 * del flujo (Thinking → Transición → Resumen → Done/Retry) vía [AnimatedContent]. Durante el flujo
 * el pager queda compuesto pero bloqueado e invisible a TalkBack (`clearAndSetSemantics`).
 *
 * El modo de apariencia ([themeMode]/[onThemeMode]) viaja desde `MainActivity` hasta AJUSTES.
 *
 * BIENVENIDA: en el primer arranque (sin sesión o sin repo, y onboarding sin completar) se monta
 * [WelcomeScreen] como capa SUPERIOR del [Box] (sobre pager y overlay), gateada por [showWelcome].
 * El welcome da de alta sesión + repo y pone `AppPrefs.onboardingDone = true`; AJUSTES es la
 * superficie para editar/modificar después lo que configuró.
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
        val context = LocalContext.current
        val service = remember(context) { IntentService(context.applicationContext) }
        val voiceService = remember(context) { VoiceService(context.applicationContext) }
        val micRecorder = remember { MicRecorder(SPHERE_COLS) }
        val chat = remember { ChatController() }
        val flow = remember { FlowController(scope, service, voiceService) }
        val browsing = flow.browsing
        val keyboard = LocalSoftwareKeyboardController.current

        // BIENVENIDA: mostrar si falta sesión O repo, salvo que el onboarding ya se completara (evita
        // re-mostrarla a usuarios ya configurados de builds previas). Se evalúa una vez al entrar.
        val prefs = remember(context) { AppPrefs(context) }
        val tokenStore = remember(context) { AndroidKeystoreTokenStore(context) }
        var showWelcome by remember {
            mutableStateOf((tokenStore.load() == null || prefs.repo.isBlank()) && !prefs.onboardingDone)
        }

        // Permiso de micrófono (PELIGROSO, runtime). Se solicita al intentar grabar; sin concesión NO
        // se captura audio. Tras conceder, el usuario vuelve a mantener para grabar.
        var hasMicPermission by remember {
            mutableStateOf(
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
            )
        }
        val micPermissionLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted -> hasMicPermission = granted }

        // Al arrancar un flujo (overlay sobre el pager), oculta el teclado. El campo de CHAT además se
        // desactiva (`active=browsing`), que es lo que de verdad cierra la sesión de IME.
        LaunchedEffect(browsing) {
            if (!browsing) keyboard?.hide()
        }

        // Ciclo de vida del micrófono. Sin esto, recrear la Activity (rotación/tema/idioma/multiventana)
        // durante una grabación dejaba el [MicRecorder] anterior huérfano con el micro y un hilo vivos.
        //  - onDispose → stop(): libera AudioRecord + hilo si la composición se destruye.
        //  - onLimitReached: al tope duro (~60 s) finaliza la grabación como un "soltar" normal (envía
        //    el PCM y suelta el micro), en vez de mantenerlo abierto.
        // (La Activity declara configChanges para que la rotación NO recree y la nota en curso no se
        //  pierda; este efecto cubre las recreaciones que sí ocurran.)
        DisposableEffect(micRecorder) {
            micRecorder.onLimitReached = {
                if (recording) {
                    recording = false
                    flow.submitVoice(micRecorder.stop())
                }
            }
            onDispose {
                micRecorder.onLimitReached = null
                micRecorder.stop()
            }
        }

        Box(Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .then(if (browsing && !showWelcome) Modifier else Modifier.clearAndSetSemantics {}),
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
                        Page.HISTORIAL -> HistorialScreen()
                        Page.AUDIO -> AudioScreen(
                            recording = recording,
                            amplitude = micRecorder,
                            onHoldStart = {
                                if (hasMicPermission) {
                                    recording = true
                                    micRecorder.start()
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            onHoldRelease = {
                                if (recording) {
                                    recording = false
                                    flow.submitVoice(micRecorder.stop())
                                }
                            },
                        )
                        Page.CHAT -> ChatScreen(
                            input = chat.input,
                            onInput = chat::onInput,
                            onSend = { if (chat.input.isNotBlank()) { flow.submitChat(chat.input); chat.clear() } },
                            active = browsing,
                        )
                        Page.MANUAL -> ManualScreen(service = service)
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
                    is AppPhase.Thinking -> FlowSurface {
                        ThinkingScreen(
                            label = if (phase.source == SRC_TRANSCRIBING) "TRANSCRIBIENDO" else "INTERPRETANDO",
                            onCancel = flow::cancel,
                        )
                    }
                    is AppPhase.Applying -> FlowSurface { ThinkingScreen(label = "CREANDO") }
                    is AppPhase.Transitioning -> FlowSurface { TransitionScreen(onDone = flow::onTransitionDone) }
                    is AppPhase.Summary -> FlowSurface {
                        SummaryScreen(phase.draft, flow::editDraft, flow::confirm, flow::reject)
                    }
                    is AppPhase.Done -> FlowSurface { SuccessFlash() }
                    is AppPhase.Error -> FlowSurface {
                        ErrorScreen(
                            message = phase.message,
                            retryable = phase.retryable,
                            onRetry = flow::retry,
                            onDismiss = flow::dismissError,
                        )
                    }
                }
            }

            // Capa superior: BIENVENIDA del primer arranque (sobre pager y overlay).
            if (showWelcome) {
                WelcomeScreen(onFinished = { showWelcome = false })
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
    val labels = listOf("AJUSTES", "HISTORIAL", "VOZ", "CHAT", "MANUAL")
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
