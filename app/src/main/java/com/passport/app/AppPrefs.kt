package com.passport.app

import android.content.Context
import com.passport.app.ui.theme.ThemeMode

/**
 * Configuración NO secreta de la app: `client_id` de la OAuth App (es público), repo de sync
 * (`owner/repo`), rama, modo de apariencia y el flag de onboarding. El token (secreto) va aparte y
 * cifrado en [com.passport.app.auth.AndroidKeystoreTokenStore].
 */
class AppPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("passport_config", Context.MODE_PRIVATE)

    var clientId: String
        get() = prefs.getString(K_CLIENT_ID, "").orEmpty()
        set(v) { prefs.edit().putString(K_CLIENT_ID, v.trim()).apply() }

    /** Formato `owner/repo`. */
    var repo: String
        get() = prefs.getString(K_REPO, "").orEmpty()
        set(v) { prefs.edit().putString(K_REPO, v.trim()).apply() }

    var branch: String
        get() = prefs.getString(K_BRANCH, "main").orEmpty().ifBlank { "main" }
        set(v) { prefs.edit().putString(K_BRANCH, v.trim().ifBlank { "main" }).apply() }

    /** Modo de apariencia (SYSTEM/LIGHT/DARK). Parseo defensivo: un valor desconocido cae a SYSTEM. */
    var themeMode: ThemeMode
        get() = runCatching { ThemeMode.valueOf(prefs.getString(K_THEME, null) ?: "") }
            .getOrDefault(ThemeMode.SYSTEM)
        set(v) { prefs.edit().putString(K_THEME, v.name).apply() }

    /**
     * SEAM para la Fase 6.x — guía de bienvenida (welcome) del primer arranque. `false` mientras el
     * usuario no haya completado el alta inicial de repo + sesión; el welcome se mostrará gateando en
     * este flag y lo pondrá a `true` al terminar. Hoy NADIE lo lee aún (gancho intencional, ver
     * `AppRoot` y estructura.md); AJUSTES es la superficie de edición posterior a la bienvenida.
     */
    var onboardingDone: Boolean
        get() = prefs.getBoolean(K_ONBOARDING, false)
        set(v) { prefs.edit().putBoolean(K_ONBOARDING, v).apply() }

    private companion object {
        const val K_CLIENT_ID = "client_id"
        const val K_REPO = "repo"
        const val K_BRANCH = "branch"
        const val K_THEME = "theme_mode"
        const val K_ONBOARDING = "onboarding_done"
    }
}
