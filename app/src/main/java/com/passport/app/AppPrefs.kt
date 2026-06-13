package com.passport.app

import android.content.Context

/**
 * Configuración NO secreta de la app: `client_id` de la OAuth App (es público), repo de sync
 * (`owner/repo`) y rama. El token (secreto) va aparte y cifrado en
 * [com.passport.app.auth.AndroidKeystoreTokenStore].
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

    private companion object {
        const val K_CLIENT_ID = "client_id"
        const val K_REPO = "repo"
        const val K_BRANCH = "branch"
    }
}
