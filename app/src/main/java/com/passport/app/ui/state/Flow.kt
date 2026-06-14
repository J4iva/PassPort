package com.passport.app.ui.state

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.passport.app.intent.IntentService
import com.passport.app.voice.VoiceService
import com.passport.core.model.NoteMode
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class DraftKind { TASK, EVENT, NOTE, SESSION }

/**
 * Borrador editable de una intención. Las fechas van como TEXTO (las re-parsea
 * [DraftIntent.toIntent] con el resolutor determinista al confirmar). [noteMode] preserva el modo
 * de la NOTA (dictado/elaborar) en el viaje Intent→Draft→Intent.
 */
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
    val noteMode: NoteMode = NoteMode.DICTATED,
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

/** Origen de un `Thinking` → etiqueta de la pantalla de espera (TRANSCRIBIENDO vs INTERPRETANDO). */
const val SRC_TRANSCRIBING = "transcribiendo"
const val SRC_INTERPRETING = "interpretando"

/**
 * Holder del flujo (en AppRoot). CHAT y VOZ son REALES: `submitChat(text)`/`submitVoice(pcm)`
 * producen texto (la voz transcribe primero con Vosk vía [VoiceService]) → Gemma interpreta (vía
 * [IntentService], en IO) → resumen editable → `confirm()` reconstruye la intención y la sube al repo.
 * Idempotente: si no estamos en Browsing, ignora (evita doble disparo gesto/onClick de TalkBack).
 */
@Stable
class FlowController(
    private val scope: CoroutineScope,
    private val intents: IntentService,
    private val voice: VoiceService,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    var phase by mutableStateOf<AppPhase>(AppPhase.Browsing)
        private set

    val browsing: Boolean get() = phase is AppPhase.Browsing

    // Para "reintentar": el último texto (re-interpretar) y el último borrador (re-aplicar).
    private var lastText: String? = null
    private var lastDraft: DraftIntent? = null
    private var errorFromApply = false

    // Token de generación del flujo. Se incrementa en CADA acción que inicia o aborta un flujo
    // (submit/cancel/retry/confirm/reject/dismiss). Cada corrutina captura su generación al lanzarse
    // y, antes de mutar `phase` tras un `await`, comprueba que sigue siendo la vigente. Así una
    // corrutina vieja (p. ej. una transcripción que se creyó cancelada) NO puede pisar el flujo nuevo.
    // Todo se muta en el hilo de UI (scope de Compose), así que un Int simple basta (sin sincronización).
    private var gen = 0

    /** VOZ real: PCM grabado → transcribir (Vosk, IO) → interpretar con el pipeline del chat. */
    fun submitVoice(pcm: ByteArray) {
        if (!browsing) return
        val my = ++gen
        phase = AppPhase.Thinking(SRC_TRANSCRIBING)
        scope.launch {
            try {
                val text = voice.transcribe(pcm)
                if (my != gen) return@launch // cancelado o reemplazado por un flujo más nuevo
                if (text.isBlank()) {
                    phase = AppPhase.Error("No te he entendido. Inténtalo otra vez.", retryable = false)
                } else {
                    lastText = text
                    interpret(text, my) // mismo flujo lógico: conserva la generación
                }
            } catch (e: Exception) {
                if (my == gen) {
                    errorFromApply = false
                    phase = AppPhase.Error(friendly(e), retryable = false)
                }
            }
        }
    }

    /** CHAT real: enviar texto → Gemma interpreta (IO) → resumen editable. */
    fun submitChat(text: String) {
        if (!browsing || text.isBlank()) return
        lastText = text
        interpret(text, ++gen)
    }

    private fun interpret(text: String, generation: Int) {
        phase = AppPhase.Thinking(SRC_INTERPRETING)
        scope.launch {
            try {
                val intent = intents.interpret(text)
                if (generation == gen) phase = AppPhase.Transitioning(intent.toDraft(zone))
            } catch (e: Exception) {
                if (generation == gen) {
                    errorFromApply = false
                    phase = AppPhase.Error(friendly(e), retryable = true)
                }
            }
        }
    }

    /** Botón "cancelar" de la espera: incrementa la generación (la corrutina en curso quedará
     *  invalidada y no avanzará) y vuelve al pager. El trabajo nativo en vuelo se descarta. */
    fun cancel() {
        if (phase is AppPhase.Thinking) { gen++; phase = AppPhase.Browsing }
    }

    fun openSummaryDirect(draft: DraftIntent) {
        if (!browsing) return
        gen++ // invalida cualquier corrutina previa antes de entrar al flujo manual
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
        lastDraft = draft
        val my = ++gen
        phase = AppPhase.Applying(draft)
        confirmDraft(draft, my)
    }

    private suspend fun finishDone() {
        phase = AppPhase.Done
        delay(850)
        if (phase is AppPhase.Done) phase = AppPhase.Browsing
    }

    /** Rechazar = desechar el resumen y volver al pager (sin paso intermedio). */
    fun reject() {
        (phase as? AppPhase.Summary)?.let { gen++; phase = AppPhase.Browsing }
    }

    /** Pantalla de error: reintenta lo que falló (interpretar o aplicar). */
    fun retry() {
        if (phase !is AppPhase.Error) return
        if (errorFromApply) {
            val draft = lastDraft ?: run { gen++; phase = AppPhase.Browsing; return }
            val my = ++gen
            phase = AppPhase.Applying(draft)
            confirmDraft(draft, my)
        } else {
            val text = lastText ?: run { gen++; phase = AppPhase.Browsing; return }
            interpret(text, ++gen)
        }
    }

    private fun confirmDraft(draft: DraftIntent, generation: Int) {
        scope.launch {
            try {
                intents.apply(draft.toIntent(zone))
                if (generation == gen) finishDone()
            } catch (e: Exception) {
                if (generation == gen) {
                    errorFromApply = true
                    phase = AppPhase.Error(friendly(e), retryable = true)
                }
            }
        }
    }

    /** Pantalla de error: descartar y volver al pager. */
    fun dismissError() {
        if (phase is AppPhase.Error) { gen++; phase = AppPhase.Browsing }
    }

    /** Mensaje apto para UI: las excepciones del servicio/borrador ya traen texto seguro (sin secretos). */
    private fun friendly(e: Throwable): String =
        e.message?.takeIf { it.isNotBlank() } ?: "Algo salió mal. Inténtalo de nuevo."
}
