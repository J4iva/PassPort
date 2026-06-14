package com.passport.app.ui.theme

/**
 * Modo de apariencia elegido por el usuario en AJUSTES. [SYSTEM] sigue el modo claro/oscuro del
 * sistema (comportamiento por defecto, fiel a estetica.md §3); [LIGHT]/[DARK] lo fuerzan. Persiste
 * en [com.passport.app.AppPrefs.themeMode] y se aplica en `MainActivity` vía `PassportTheme(darkTheme)`.
 */
enum class ThemeMode { SYSTEM, LIGHT, DARK }
