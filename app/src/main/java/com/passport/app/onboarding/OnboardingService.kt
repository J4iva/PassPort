package com.passport.app.onboarding

import android.content.Context
import com.passport.app.AppPrefs
import com.passport.app.auth.AndroidKeystoreTokenStore
import com.passport.app.git.GitHubAccountClient
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Precondición no cumplida (sin sesión, fallo de red…): mensaje apto para mostrar al usuario. */
class OnboardingServiceException(message: String) : Exception(message)

/**
 * Orquesta la configuración inicial del WELCOME: listar/crear el repo de sync tras el login y
 * persistir la elección. Sigue el patrón seguro de [com.passport.app.intent.IntentService] /
 * [com.passport.app.history.HistoryService] (token cifrado en Keystore, repo en [AppPrefs], red en
 * [Dispatchers.IO]). El login interactivo (Device Flow) lo conduce la UI con
 * [com.passport.app.auth.DeviceLoginRunner]; aquí solo se usa el token ya guardado.
 */
class OnboardingService(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = AppPrefs(appContext)
    private val tokenStore = AndroidKeystoreTokenStore(appContext)

    fun hasSession(): Boolean = tokenStore.load() != null
    fun hasRepo(): Boolean = prefs.repo.isNotBlank()

    /** Repos del usuario para el selector. Requiere sesión iniciada. */
    suspend fun listRepos(): List<GitHubAccountClient.RepoInfo> = withContext(Dispatchers.IO) {
        val token = tokenStore.load()
            ?: throw OnboardingServiceException("Primero inicia sesión con GitHub.")
        try {
            GitHubAccountClient(token).listRepos()
        } catch (e: IOException) {
            throw OnboardingServiceException("No se pudieron cargar tus repos. Revisa tu conexión.")
        }
    }

    /** Crea un repo privado, lo selecciona y persiste. Requiere sesión iniciada. */
    suspend fun createRepo(name: String): GitHubAccountClient.RepoInfo = withContext(Dispatchers.IO) {
        val token = tokenStore.load()
            ?: throw OnboardingServiceException("Primero inicia sesión con GitHub.")
        val clean = name.trim()
        if (clean.isBlank()) throw OnboardingServiceException("Escribe un nombre para el repo.")
        val info = try {
            GitHubAccountClient(token).createRepo(clean, isPrivate = true)
        } catch (e: IOException) {
            throw OnboardingServiceException("No se pudo crear el repo (¿el nombre ya existe?).")
        }
        select(info)
        info
    }

    /** Persiste el repo elegido (owner/repo + rama por defecto) y cierra el onboarding. */
    fun select(info: GitHubAccountClient.RepoInfo) {
        prefs.repo = info.fullName
        prefs.branch = info.defaultBranch.ifBlank { "main" }
        prefs.onboardingDone = true
    }
}
