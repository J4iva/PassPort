package com.passport.app.intent

import android.content.Context
import com.passport.app.AppPrefs
import com.passport.app.auth.AndroidKeystoreTokenStore
import com.passport.app.git.AndroidRestGateway
import com.passport.app.llm.LiteRtTextGenerator
import com.passport.app.llm.ModelManager
import com.passport.core.intent.LlmIntentExtractor
import com.passport.core.model.Intent
import com.passport.core.service.Outcome
import com.passport.core.service.PassportService
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Precondición no cumplida (sin modelo / sin sesión / sin repo): mensaje apto para mostrar al usuario. */
class IntentServiceException(message: String) : Exception(message)

/**
 * Orquestador del camino REAL del chat/manual: interpretar texto con Gemma on-device y aplicar la
 * intención al repo de GitHub. Centraliza el cableado (login → extractor → gateway → service) para
 * reutilizarlo desde toda la UI (chat/manual/voz).
 *
 * Seguridad (modo contingencia): el token vive SOLO cifrado en Keystore ([AndroidKeystoreTokenStore])
 * y nunca se loguea ni se incluye en mensajes; la salida del LLM se trata como entrada no confiable
 * (la valida el núcleo). Todo el trabajo bloqueante corre en [Dispatchers.IO].
 */
class IntentService(
    context: Context,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    private val appContext = context.applicationContext
    private val prefs = AppPrefs(appContext)
    private val tokenStore = AndroidKeystoreTokenStore(appContext)

    /** Interpreta texto libre → [Intent] con Gemma on-device. La 1ª llamada carga el modelo (segundos). */
    suspend fun interpret(text: String): Intent = withContext(Dispatchers.IO) {
        val model = ModelManager(appContext).installedModel()
            ?: throw IntentServiceException(
                "Aún no has descargado el modelo de IA. Actívalo en Ajustes → Modelo IA."
            )
        val gen = LiteRtTextGenerator(appContext, model.file(appContext).absolutePath)
        val extractor = LlmIntentExtractor(gen, zone)
        extractor.extract(text.trim())
    }

    /** Aplica la intención (crea registros + push al repo). Verifica sesión y repo antes de tocar red. */
    suspend fun apply(intent: Intent): Outcome = withContext(Dispatchers.IO) {
        val token = tokenStore.load()
            ?: throw IntentServiceException("No has iniciado sesión con GitHub. Hazlo desde Ajustes.")
        val parts = prefs.repo.trim().split("/").map { it.trim() }
        if (parts.size != 2 || parts[0].isBlank() || parts[1].isBlank()) {
            throw IntentServiceException("Configura el repo de sync (owner/repo) en Ajustes.")
        }
        val worktree = appContext.filesDir.toPath().resolve("worktree")
        val gateway = AndroidRestGateway(token, parts[0], parts[1], prefs.branch.ifBlank { "main" }, worktree)
        val service = PassportService(gateway, zone)
        service.apply(intent)
    }
}
