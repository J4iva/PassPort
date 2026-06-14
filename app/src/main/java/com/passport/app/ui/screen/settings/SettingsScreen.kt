package com.passport.app.ui.screen.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.passport.app.AppPrefs
import com.passport.app.auth.AndroidKeystoreTokenStore
import com.passport.app.auth.DeviceLoginRunner
import com.passport.app.auth.GitHubDeviceAuth
import com.passport.app.git.GitHubRestClient
import com.passport.app.ui.ascii.Ascii
import com.passport.app.ui.ascii.AsciiButton
import com.passport.app.ui.ascii.AsciiRule
import com.passport.app.ui.ascii.AsciiTextField
import com.passport.app.ui.copyToClipboard
import com.passport.app.ui.openBrowser
import com.passport.app.ui.screen.model.ModelDownloadPanel
import com.passport.app.ui.theme.ThemeMode
import com.passport.app.ui.theme.UppercaseLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Panel AJUSTES en la estética terminal (estetica.md): edita/modifica lo que en el primer arranque
 * configurará el welcome (ver `WelcomeScreen`). Tres secciones separadas por [AsciiRule]:
 *
 * - **SESIÓN** — login con GitHub (Device Flow) + `client_id` y cierre de sesión (token cifrado en
 *   Keystore), con componentes ASCII y estado sin emojis de color (`✓`/`✗`/texto, foco por tinta
 *   vs gris — nunca color).
 * - **REPO** — `owner/repo` y rama (persisten en [AppPrefs]) + "probar conexión".
 * - **APARIENCIA** — modo claro/oscuro/sistema; el estado vive en `MainActivity`
 *   ([themeMode]/[onThemeMode]) para recomponer el tema al instante.
 */
@Composable
fun SettingsScreen(
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier,
) {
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
    var probeStatus by remember { mutableStateOf("") }
    var probing by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        Spacer(Modifier.height(8.dp))
        UppercaseLabel("AJUSTES", color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(6.dp))
        Text(
            "edita repo, sesión y apariencia",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))

        // ── SESIÓN ──────────────────────────────────────────────────────────────────
        SectionHeader("SESIÓN")
        StatusLine(
            if (tokenPresent) "${Ascii.TICK} sesión iniciada · token cifrado"
            else "${Ascii.DOT} sin sesión",
        )
        Spacer(Modifier.height(12.dp))
        UppercaseLabel("CLIENT_ID")
        Spacer(Modifier.height(2.dp))
        AsciiTextField(
            value = clientId,
            onValueChange = { clientId = it; prefs.clientId = it },
            onSend = {},
            prompt = "",
            placeholder = "GitHub OAuth client_id (público)",
            label = "client_id de GitHub",
            enabled = !busy,
        )
        Spacer(Modifier.height(4.dp))
        AsciiRule()
        Spacer(Modifier.height(12.dp))
        AsciiButton(
            label = if (tokenPresent) "VOLVER A INICIAR SESIÓN" else "INICIAR SESIÓN CON GITHUB",
            enabled = !busy && clientId.isNotBlank(),
            onClick = {
                busy = true
                userCodeInfo = null
                status = "Pidiendo código a GitHub…"
                scope.launch {
                    try {
                        val runner = DeviceLoginRunner(GitHubDeviceAuth(clientId.trim()))
                        val result = runner.run(
                            onUserCode = { code, uri ->
                                userCodeInfo = "Tu código: $code\nÁbrelo en: $uri\n" +
                                    "(lo he copiado al portapapeles y abro el navegador)"
                                copyToClipboard(context, code)
                                openBrowser(context, uri)
                                status = "Esperando tu autorización en el navegador…"
                            },
                            onWaiting = { status = it },
                        )
                        when (result) {
                            is DeviceLoginRunner.Result.Success -> {
                                tokenStore.save(result.token)
                                tokenPresent = true
                                userCodeInfo = null
                                status = "${Ascii.TICK} sesión iniciada · token cifrado (Keystore)"
                            }
                            is DeviceLoginRunner.Result.Failed -> {
                                status = "${Ascii.CROSS} falló la autorización: ${result.reason}"
                                userCodeInfo = null
                            }
                            DeviceLoginRunner.Result.Expired -> {
                                status = "${Ascii.DOT} el código caducó sin autorizar · reinténtalo"
                                userCodeInfo = null
                            }
                        }
                        busy = false
                    } catch (e: Exception) {
                        status = "${Ascii.CROSS} error: ${e.message}"
                        userCodeInfo = null
                        busy = false
                    }
                }
            },
        )
        if (tokenPresent) {
            AsciiButton(
                label = "CERRAR SESIÓN",
                enabled = !busy,
                onClick = {
                    tokenStore.clear()
                    tokenPresent = false
                    status = "${Ascii.DOT} sesión cerrada"
                },
            )
        }
        userCodeInfo?.let {
            Spacer(Modifier.height(6.dp))
            StatusLine(it)
        }
        if (status.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            StatusLine(status)
        }
        Spacer(Modifier.height(20.dp))

        // ── REPO ────────────────────────────────────────────────────────────────────
        SectionHeader("REPO")
        UppercaseLabel("OWNER/REPO")
        Spacer(Modifier.height(2.dp))
        AsciiTextField(
            value = repo,
            onValueChange = { repo = it; prefs.repo = it },
            onSend = {},
            prompt = "",
            placeholder = "p. ej. jaime/passport-data",
            label = "repo de sync owner/repo",
        )
        Spacer(Modifier.height(4.dp))
        AsciiRule()
        Spacer(Modifier.height(12.dp))
        UppercaseLabel("RAMA")
        Spacer(Modifier.height(2.dp))
        AsciiTextField(
            value = branch,
            onValueChange = { branch = it; prefs.branch = it },
            onSend = {},
            prompt = "",
            placeholder = "main",
            label = "rama del repo",
        )
        Spacer(Modifier.height(4.dp))
        AsciiRule()
        Spacer(Modifier.height(12.dp))
        AsciiButton(
            label = "PROBAR CONEXIÓN",
            enabled = tokenPresent && repo.isNotBlank() && !probing,
            onClick = {
                probing = true
                probeStatus = "${Ascii.DOT} probando conexión…"
                scope.launch {
                    probeStatus = withContext(Dispatchers.IO) {
                        runCatching {
                            val token = tokenStore.load() ?: error("no hay token; inicia sesión")
                            val parts = repo.trim().split("/").map { it.trim() }
                            require(parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
                                "el repo debe ser owner/repo"
                            }
                            GitHubRestClient(token, parts[0], parts[1]).probe()
                        }.fold({ "${Ascii.TICK} $it" }, { "${Ascii.CROSS} ${it.message}" })
                    }
                    probing = false
                }
            },
        )
        if (probeStatus.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            StatusLine(probeStatus)
        }
        Spacer(Modifier.height(20.dp))

        // ── MODELO IA ───────────────────────────────────────────────────────────────
        SectionHeader("MODELO IA")
        Text(
            "para VOZ y CHAT · se descarga una vez",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        ModelDownloadPanel()
        Spacer(Modifier.height(20.dp))

        // ── APARIENCIA ──────────────────────────────────────────────────────────────
        SectionHeader("APARIENCIA")
        UppercaseLabel("TEMA")
        Spacer(Modifier.height(6.dp))
        ThemeSelector(current = themeMode, onSelect = onThemeMode)
        Spacer(Modifier.height(8.dp))
    }
}

/** Cabecera de sección: regla fina + etiqueta en MAYÚSCULAS en tinta plena. */
@Composable
private fun SectionHeader(title: String) {
    AsciiRule()
    Spacer(Modifier.height(10.dp))
    UppercaseLabel(title, color = MaterialTheme.colorScheme.onBackground)
    Spacer(Modifier.height(10.dp))
}

/** Línea de estado/diagnóstico en gris secundario (multilínea permitida). */
@Composable
private fun StatusLine(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * Selector de tema tri-estado con el patrón visual del indicador de página: el activo se envuelve
 * `·LABEL·` y va en tinta plena; los demás en gris. Accesible como grupo de radios: cada opción es
 * `selectable(role = RadioButton)` con su label limpio (los `·` decorativos se silencian).
 */
@Composable
private fun ThemeSelector(current: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.Start,
    ) {
        ThemeMode.entries.forEach { mode ->
            ThemeOption(
                label = themeLabel(mode),
                selected = mode == current,
                onClick = { onSelect(mode) },
            )
        }
    }
}

@Composable
private fun ThemeOption(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = label }, // label limpio; el `·` decorativo se silencia
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (selected) "·$label·" else label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (selected) MaterialTheme.colorScheme.onBackground
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .clearAndSetSemantics {},
        )
    }
}

private fun themeLabel(mode: ThemeMode): String = when (mode) {
    ThemeMode.SYSTEM -> "SISTEMA"
    ThemeMode.LIGHT -> "CLARO"
    ThemeMode.DARK -> "OSCURO"
}
