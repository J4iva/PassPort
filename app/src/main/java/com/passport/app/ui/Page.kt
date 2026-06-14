package com.passport.app.ui

/**
 * Páginas del pager horizontal, en orden físico izquierda→derecha. Audio es el home (centro):
 * desde Audio, deslizar dcha→izq lleva a Chat→Manual; deslizar izq→dcha lleva a Historial→Ajustes.
 * HISTORIAL queda entre AJUSTES (izq) y VOZ/AUDIO (dcha).
 */
enum class Page { SETTINGS, HISTORIAL, AUDIO, CHAT, MANUAL }
