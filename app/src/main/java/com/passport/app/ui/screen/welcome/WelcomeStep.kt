package com.passport.app.ui.screen.welcome

/**
 * Pasos del WELCOME, en orden. Bloque explicativo (INTRO + HOW_*) seguido de la configuración
 * (CONNECT → REPO) y el cierre (DONE). [next]/[prev] saturan en los extremos.
 */
enum class WelcomeStep {
    INTRO, HOW_VOICE, HOW_CHAT, HOW_HISTORY, CONNECT, REPO, MODEL, DONE;

    fun next(): WelcomeStep = entries.getOrElse(ordinal + 1) { DONE }
    fun prev(): WelcomeStep = entries.getOrElse(ordinal - 1) { INTRO }
}
