package com.passport.app.ui.screen.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.passport.app.AppPrefs
import com.passport.app.auth.AndroidKeystoreTokenStore
import com.passport.app.auth.GitHubDeviceAuth
import com.passport.app.git.AndroidRestGateway
import com.passport.app.git.GitHubRestClient
import com.passport.app.llm.LiteRtTextGenerator
import com.passport.core.intent.LlmIntentExtractor
import com.passport.core.model.TaskIntent
import com.passport.core.service.PassportService
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Flujo legacy de configuración/diagnóstico portado tal cual del andamio de desarrollo (era
 * `MainActivity.AppScreen`): login con GitHub (Device Flow) + token cifrado, "probar conexión",
 * push de prueba y la interpretación on-device con Gemma. Se conserva ÍNTEGRO y se reengancha desde
 * la pantalla de Ajustes; la UI nueva (audio/chat/manual) lo irá sustituyendo por vías propias.
 */
@Composable
fun LegacySettingsContent() {
    val context = LocalContext.current
    val prefs = remember { AppPrefs(context) }
    val tokenStore = remember { AndroidKeystoreTokenStore(context) }
    val scope = rememberCoroutineScope()

    var clientId by remember { mutableStateOf(prefs.clientId) }
    var repo by remember { mutableStateOf(prefs.repo) }
    var branch by remember { mutableStateOf(prefs.branch) }
    var tokenPresent by remember { mutableStateOf(tokenStore.load() != null) }
    var status by remember { mutableStateOf("") }
    var userCodeInfo by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var pushStatus by remember { mutableStateOf("") }
    var pushing by remember { mutableStateOf(false) }
    var nlText by remember { mutableStateOf("") }
    var nlStatus by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("PassPort — sesión y repo", style = MaterialTheme.typography.titleLarge)
        Text(
            if (tokenPresent) "Estado: sesión iniciada ✅ (token cifrado guardado)"
            else "Estado: sin sesión",
            style = MaterialTheme.typography.bodyMedium
        )

        OutlinedTextField(
            value = clientId,
            onValueChange = { clientId = it; prefs.clientId = it },
            label = { Text("GitHub OAuth client_id (público)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = repo,
            onValueChange = { repo = it; prefs.repo = it },
            label = { Text("Repo de sync (owner/repo)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = branch,
            onValueChange = { branch = it; prefs.branch = it },
            label = { Text("Rama") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
            modifier = Modifier.fillMaxWidth()
        )

        Button(
            enabled = !busy && clientId.isNotBlank(),
            onClick = {
                busy = true
                userCodeInfo = null
                status = "Pidiendo código a GitHub…"
                scope.launch {
                    try {
                        val auth = GitHubDeviceAuth(clientId.trim())
                        val dc = withContext(Dispatchers.IO) { auth.requestDeviceCode() }
                        android.util.Log.i("PassPortAuth", "device code OK, user_code=" + dc.userCode + " interval=" + dc.intervalSeconds)
                        userCodeInfo = "Tu código: ${dc.userCode}\nÁbrelo en: ${dc.verificationUri}\n" +
                            "(lo he copiado al portapapeles y abro el navegador)"
                        copyToClipboard(context, dc.userCode)
                        openBrowser(context, dc.verificationUri)
                        status = "Esperando tu autorización en el navegador…"
                        var interval = dc.intervalSeconds.coerceAtLeast(5)
                        var elapsed = 0
                        while (elapsed < dc.expiresInSeconds) {
                            delay(interval * 1000L)
                            elapsed += interval
                            val r = try {
                                withContext(Dispatchers.IO) { auth.pollOnce(dc.deviceCode) }
                            } catch (e: Exception) {
                                // Fallo de red transitorio (VPN parpadea, app en 2º plano…):
                                // NO abortar; reintentar en el siguiente intervalo.
                                android.util.Log.w("PassPortAuth", "poll red KO (reintento): " + e.javaClass.simpleName + ": " + e.message)
                                status = "Esperando autorización… (red inestable, reintentando)"
                                continue
                            }
                            android.util.Log.i("PassPortAuth", "poll -> " + r.javaClass.simpleName)
                            when (r) {
                                is GitHubDeviceAuth.PollResult.Success -> {
                                    tokenStore.save(r.token)
                                    tokenPresent = true
                                    userCodeInfo = null
                                    status = "✅ Sesión iniciada. Token guardado cifrado (Keystore)."
                                    busy = false
                                    return@launch
                                }
                                GitHubDeviceAuth.PollResult.Pending -> { /* seguir esperando */ }
                                is GitHubDeviceAuth.PollResult.SlowDown ->
                                    interval = r.newIntervalSeconds.coerceAtLeast(interval + 5)
                                is GitHubDeviceAuth.PollResult.Failed -> {
                                    status = "❌ Falló la autorización: ${r.error}"
                                    userCodeInfo = null
                                    busy = false
                                    return@launch
                                }
                            }
                        }
                        status = "⌛ El código caducó sin autorizar. Reinténtalo."
                        userCodeInfo = null
                        busy = false
                    } catch (e: Exception) {
                        status = "❌ Error: ${e.message}"
                        userCodeInfo = null
                        busy = false
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (tokenPresent) "Volver a iniciar sesión con GitHub" else "Iniciar sesión con GitHub") }

        if (tokenPresent) {
            OutlinedButton(
                onClick = { tokenStore.clear(); tokenPresent = false; status = "Sesión cerrada." },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Cerrar sesión (borrar token)") }
        }

        Button(
            enabled = tokenPresent && repo.isNotBlank() && !pushing,
            onClick = {
                pushing = true
                pushStatus = "Probando conexión…"
                scope.launch {
                    pushStatus = withContext(Dispatchers.IO) {
                        runCatching {
                            val token = tokenStore.load() ?: error("No hay token; inicia sesión.")
                            val parts = repo.trim().split("/").map { it.trim() }
                            require(parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
                                "El repo debe ser owner/repo"
                            }
                            GitHubRestClient(token, parts[0], parts[1]).probe()
                        }.fold({ "🔎 $it" }, { "❌ " + it.message })
                    }
                    pushing = false
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Probar conexión") }

        Button(
            enabled = tokenPresent && repo.isNotBlank() && !pushing,
            onClick = {
                pushing = true
                pushStatus = "Creando tarea y subiendo al repo…"
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            val token = tokenStore.load() ?: error("No hay token; inicia sesión.")
                            val parts = repo.trim().split("/").map { it.trim() }
                            require(parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
                                "El repo debe ser owner/repo"
                            }
                            val worktree = context.filesDir.toPath().resolve("worktree")
                            val gateway = AndroidRestGateway(
                                token, parts[0], parts[1], branch.ifBlank { "main" }, worktree
                            )
                            val service = PassportService(gateway, ZoneId.systemDefault())
                            val intent = TaskIntent(
                                "Probar push desde Android",
                                "Pruebas",
                                LocalDateTime.now().plusDays(1),
                                0.95
                            )
                            service.apply(intent)
                        }
                    }
                    pushStatus = result.fold(
                        onSuccess = { "✅ Subido al repo: $it" },
                        onFailure = { "❌ " + it.message }
                    )
                    pushing = false
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Crear tarea de prueba y subir (push)") }
        if (pushStatus.isNotBlank()) Text(pushStatus, style = MaterialTheme.typography.bodyMedium)

        Text("LLM on-device (Gemma)", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = nlText,
            onValueChange = { nlText = it },
            label = { Text("Escribe en lenguaje natural (p. ej. \"entregar práctica 3 de Cálculo el viernes\")") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2
        )
        Button(
            enabled = tokenPresent && repo.isNotBlank() && nlText.isNotBlank() && !pushing,
            onClick = {
                pushing = true
                nlStatus = "Cargando Gemma e interpretando… (la 1ª vez tarda unos segundos)"
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            val modelFile = java.io.File(
                                context.getExternalFilesDir(null), "gemma-3n-E2B-it-int4.litertlm"
                            )
                            require(modelFile.exists()) { "Falta el modelo en " + modelFile.absolutePath }
                            val token = tokenStore.load() ?: error("No hay token; inicia sesión.")
                            val parts = repo.trim().split("/").map { it.trim() }
                            require(parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
                                "El repo debe ser owner/repo"
                            }
                            val gen = LiteRtTextGenerator(context.applicationContext, modelFile.absolutePath)
                            val extractor = LlmIntentExtractor(gen, ZoneId.systemDefault())
                            val intent = extractor.extract(nlText.trim())
                            val worktree = context.filesDir.toPath().resolve("worktree")
                            val gateway = AndroidRestGateway(
                                token, parts[0], parts[1], branch.ifBlank { "main" }, worktree
                            )
                            val service = PassportService(gateway, ZoneId.systemDefault())
                            val outcome = service.apply(intent)
                            "$intent" to "$outcome"
                        }
                    }
                    nlStatus = result.fold(
                        onSuccess = { (intent, outcome) -> "✅ Gemma interpretó:\n$intent\n\n→ Subido al repo: $outcome" },
                        onFailure = { "❌ " + it.message }
                    )
                    pushing = false
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Interpretar y subir (Gemma on-device)") }
        if (nlStatus.isNotBlank()) Text(nlStatus, style = MaterialTheme.typography.bodySmall)

        userCodeInfo?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
        if (status.isNotBlank()) Text(status, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("user_code", text))
}

private fun openBrowser(context: Context, url: String) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
