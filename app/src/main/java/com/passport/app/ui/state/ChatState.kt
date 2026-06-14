package com.passport.app.ui.state

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Holder MÍNIMO del CHAT: solo el texto en edición. CHAT ya NO guarda historial de burbujas; al
 * enviar, AppRoot dispara el MISMO flujo que VOZ ([FlowController.submitChat]: interpretando →
 * resumen). La pantalla es stateless.
 */
@Stable
class ChatController {
    var input by mutableStateOf("")
        private set

    fun onInput(text: String) {
        input = text
    }

    fun clear() {
        input = ""
    }
}
