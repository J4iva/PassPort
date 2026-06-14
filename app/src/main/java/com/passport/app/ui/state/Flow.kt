package com.passport.app.ui.state

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class DraftKind { TASK, EVENT, NOTE, SESSION }

/** Borrador editable de una intención (maqueta: fechas como texto; el inc.7e parsea en `toIntent`). */
data class DraftIntent(
    val kind: DraftKind = DraftKind.TASK,
    val title: String = "",
    val subjectName: String = "",
    val dueLocal: String = "",
    val startLocal: String = "",
    val endLocal: String = "",
    val body: String = "",
    val doubts: String = "",
    val plannedMin: Int = 0,
    val confidence: Double = 0.0,
)

/** Máquina de fases del flujo (overlay sobre el pager). Incluye Applying/Error para el cableado real. */
sealed interface AppPhase {
    data object Browsing : AppPhase
    data class Thinking(val source: String) : AppPhase
    data class Transitioning(val draft: DraftIntent) : AppPhase
    data class Summary(val draft: DraftIntent) : AppPhase
    data class Applying(val draft: DraftIntent) : AppPhase
    data class Error(val message: String, val retryable: Boolean) : AppPhase
    data object Done : AppPhase
}

/**
 * Holder del flujo (en AppRoot). Métodos SEPARADOS por origen (Audio pasa por Thinking; Manual/Chat
 * entran directos al Resumen). Idempotente: si no estamos en Browsing, ignora (evita doble disparo
 * gesto-`finally` + `onClick` de TalkBack). `confirm()` es stub → inc.7e: `PassportService.apply`.
 */
@Stable
class FlowController(private val scope: CoroutineScope) {
    var phase by mutableStateOf<AppPhase>(AppPhase.Browsing)
        private set

    val browsing: Boolean get() = phase is AppPhase.Browsing

    fun submitAudio() = think("audio")

    /** CHAT comparte el flujo de VOZ: enviar texto → interpretando → resumen (sin historial). */
    fun submitChat() = think("chat")

    private fun think(source: String) {
        if (!browsing) return
        phase = AppPhase.Thinking(source)
        scope.launch {
            delay(1100)
            if (phase is AppPhase.Thinking) phase = AppPhase.Transitioning(FakeDraft.task())
        }
    }

    /** Botón "cancelar" de la pantalla INTERPRETANDO: aborta la interpretación → vuelve al pager.
     *  La corrutina de `think` está guardada (`if (phase is Thinking)`), así que no avanza tras esto. */
    fun cancel() {
        if (phase is AppPhase.Thinking) phase = AppPhase.Browsing
    }

    fun openSummaryDirect(draft: DraftIntent) {
        if (!browsing) return
        phase = AppPhase.Transitioning(draft)
    }

    fun onTransitionDone() {
        (phase as? AppPhase.Transitioning)?.let { phase = AppPhase.Summary(it.draft) }
    }

    fun editDraft(draft: DraftIntent) {
        if (phase is AppPhase.Summary) phase = AppPhase.Summary(draft)
    }

    fun confirm() {
        val draft = (phase as? AppPhase.Summary)?.draft ?: return
        phase = AppPhase.Applying(draft)
        scope.launch {
            delay(650) // inc.7e: PassportService.apply (Dispatchers.IO) + rama catch → Error
            phase = AppPhase.Done
            delay(850)
            if (phase is AppPhase.Done) phase = AppPhase.Browsing
        }
    }

    /** Rechazar = desechar automáticamente: el resumen se descarta y se vuelve al pager (sin paso intermedio). */
    fun reject() {
        (phase as? AppPhase.Summary)?.let { phase = AppPhase.Browsing }
    }
}

object FakeDraft {
    fun task() = DraftIntent(
        kind = DraftKind.TASK,
        title = "entregar práctica 3",
        subjectName = "Cálculo",
        dueLocal = "vie 19 jun · 23:59",
        confidence = 0.86,
    )
}
