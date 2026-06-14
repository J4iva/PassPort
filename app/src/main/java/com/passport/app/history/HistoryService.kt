package com.passport.app.history

import android.content.Context
import com.passport.app.AppPrefs
import com.passport.app.auth.AndroidKeystoreTokenStore
import com.passport.app.git.GitHubRestClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Precondición no cumplida (sin sesión / sin repo): mensaje apto para mostrar al usuario. */
class HistoryServiceException(message: String) : Exception(message)

/**
 * Lector del HISTORIAL: trae los últimos commits del repo de sync configurado vía la GitHub REST API
 * (SOLO LECTURA, no escribe nada). Centraliza el mismo cableado seguro que
 * [com.passport.app.intent.IntentService] (token cifrado en Keystore → Bearer por HTTPS, nunca
 * logueado; repo desde [AppPrefs]) y verifica las precondiciones antes de tocar la red.
 */
class HistoryService(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = AppPrefs(appContext)
    private val tokenStore = AndroidKeystoreTokenStore(appContext)

    /** Últimos [limit] commits (más recientes primero). Verifica sesión y repo antes de tocar red. */
    suspend fun recent(limit: Int = 30): List<GitHubRestClient.CommitInfo> = withContext(Dispatchers.IO) {
        val token = tokenStore.load()
            ?: throw HistoryServiceException("No has iniciado sesión con GitHub. Hazlo desde Ajustes.")
        val parts = prefs.repo.trim().split("/").map { it.trim() }
        if (parts.size != 2 || parts[0].isBlank() || parts[1].isBlank()) {
            throw HistoryServiceException("Configura el repo de sync (owner/repo) en Ajustes.")
        }
        GitHubRestClient(token, parts[0], parts[1]).commits(prefs.branch.ifBlank { "main" }, limit)
    }
}
