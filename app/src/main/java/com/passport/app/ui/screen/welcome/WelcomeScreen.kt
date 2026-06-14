package com.passport.app.ui.screen.welcome

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.passport.app.AppPrefs
import com.passport.app.auth.AndroidKeystoreTokenStore
import com.passport.app.auth.DeviceLoginRunner
import com.passport.app.auth.GitHubDeviceAuth
import com.passport.app.git.GitHubAccountClient
import com.passport.app.llm.ModelSpec
import com.passport.app.onboarding.OnboardingService
import com.passport.app.ui.screen.model.ModelDownloadPanel
import com.passport.app.ui.ascii.Ascii
import com.passport.app.ui.ascii.AsciiButton
import com.passport.app.ui.ascii.AsciiRule
import com.passport.app.ui.ascii.AsciiTextField
import com.passport.app.ui.copyToClipboard
import com.passport.app.ui.openBrowser
import com.passport.app.ui.theme.BrandWordmark
import com.passport.app.ui.theme.UppercaseLabel
import kotlinx.coroutines.launch

/**
 * Pantalla de **BIENVENIDA** del primer arranque (montada como capa superior en `AppRoot` cuando no
 * hay sesión o repo). Máquina de pasos ([WelcomeStep]): intro → cómo funciona → conectar GitHub
 * (Device Flow) → elegir/crear repo → listo. Estética terminal (mono, monocromo, mucho aire),
 * reutilizando los componentes ASCII y todo el cableado seguro (token cifrado en Keystore, nunca
 * mostrado). Al terminar llama a [onFinished] para recomponer hacia la app.
 */
@Composable
fun WelcomeScreen(onFinished: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefs = remember(context) { AppPrefs(context) }
    val tokenStore = remember(context) { AndroidKeystoreTokenStore(context) }
    val service = remember(context) { OnboardingService(context.applicationContext) }
    val scope = rememberCoroutineScope()

    var step by rememberSaveable { mutableStateOf(WelcomeStep.INTRO) }

    // Login (Device Flow). userCode/status sobreviven rotación (no perder el código a media autorización).
    var userCode by rememberSaveable { mutableStateOf("") }
    var verificationUri by rememberSaveable { mutableStateOf("") }
    var status by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var hasSession by remember { mutableStateOf(tokenStore.load() != null) }

    // Selector de repo.
    var repos by remember { mutableStateOf<List<GitHubAccountClient.RepoInfo>>(emptyList()) }
    var loadingRepos by remember { mutableStateOf(false) }
    var repoError by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }
    var newRepoName by rememberSaveable { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }

    // Carga los repos al entrar en el paso REPO (o al reintentar).
    LaunchedEffect(step, reloadKey) {
        if (step == WelcomeStep.REPO && !creating) {
            loadingRepos = true
            repoError = null
            try {
                repos = service.listRepos()
            } catch (e: Exception) {
                repoError = e.message ?: "No se pudieron cargar tus repos."
            }
            loadingRepos = false
        }
    }

    fun connect() {
        if (busy) return
        if (prefs.clientId.isBlank()) {
            status = "${Ascii.CROSS} falta el client_id · configúralo en Ajustes"
            return
        }
        busy = true
        userCode = ""
        status = "Pidiendo código a GitHub…"
        scope.launch {
            try {
                val runner = DeviceLoginRunner(GitHubDeviceAuth(prefs.clientId.trim()))
                val result = runner.run(
                    onUserCode = { code, uri ->
                        userCode = code
                        verificationUri = uri
                        status = "Autoriza en el navegador (código copiado al portapapeles)"
                        copyToClipboard(context, code)
                        openBrowser(context, uri)
                    },
                    onWaiting = { status = it },
                )
                when (result) {
                    is DeviceLoginRunner.Result.Success -> {
                        tokenStore.save(result.token)
                        hasSession = true
                        userCode = ""
                        status = "${Ascii.TICK} sesión iniciada"
                        busy = false
                        step = WelcomeStep.REPO
                    }
                    is DeviceLoginRunner.Result.Failed -> {
                        status = "${Ascii.CROSS} no se pudo autorizar: ${result.reason}"
                        userCode = ""
                        busy = false
                    }
                    DeviceLoginRunner.Result.Expired -> {
                        status = "${Ascii.DOT} el código caducó · reinténtalo"
                        userCode = ""
                        busy = false
                    }
                }
            } catch (e: Exception) {
                status = "${Ascii.CROSS} error: ${e.message}"
                userCode = ""
                busy = false
            }
        }
    }

    fun createRepo() {
        if (creating || newRepoName.isBlank()) return
        creating = true
        repoError = null
        scope.launch {
            try {
                service.createRepo(newRepoName)
                creating = false
                step = WelcomeStep.MODEL
            } catch (e: Exception) {
                repoError = e.message ?: "No se pudo crear el repo."
                creating = false
            }
        }
    }

    Surface(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp)) {
            BrandWordmark(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 10.dp))
            AsciiRule()
            Box(Modifier.fillMaxWidth().weight(1f)) {
                when (step) {
                    WelcomeStep.INTRO -> IntroStep(onStart = { step = step.next() })
                    WelcomeStep.HOW_VOICE -> HowStep(
                        title = "VOZ",
                        lines = "Mantén pulsado y habla. Tu voz se transcribe en el propio " +
                            "dispositivo y se convierte en tarea, evento, nota o sesión.",
                        onBack = { step = step.prev() },
                        onNext = { step = step.next() },
                    )
                    WelcomeStep.HOW_CHAT -> HowStep(
                        title = "CHAT · MANUAL",
                        lines = "Escribe en lenguaje natural (p. ej. «entregar la práctica 3 el " +
                            "viernes») y la app lo interpreta para que confirmes. ¿Prefieres ir al " +
                            "grano? Créalo a mano en MANUAL.",
                        onBack = { step = step.prev() },
                        onNext = { step = step.next() },
                    )
                    WelcomeStep.HOW_HISTORY -> HowStep(
                        title = "HISTORIAL",
                        lines = "Todo lo que creas se guarda en tu repositorio de GitHub. En " +
                            "HISTORIAL ves el registro de cambios de ese repo.",
                        onBack = { step = step.prev() },
                        onNext = { step = step.next() },
                    )
                    WelcomeStep.CONNECT -> ConnectStep(
                        hasSession = hasSession,
                        busy = busy,
                        userCode = userCode,
                        verificationUri = verificationUri,
                        status = status,
                        onConnect = { connect() },
                        onBack = { step = step.prev() },
                        onContinue = { step = WelcomeStep.REPO },
                    )
                    WelcomeStep.REPO -> RepoStep(
                        loading = loadingRepos,
                        creating = creating,
                        error = repoError,
                        repos = repos,
                        newRepoName = newRepoName,
                        onNewRepoName = { newRepoName = it },
                        onPick = { info -> service.select(info); step = WelcomeStep.MODEL },
                        onCreate = { createRepo() },
                        onRetry = { reloadKey++ },
                    )
                    WelcomeStep.MODEL -> ModelStep(onDone = { step = WelcomeStep.DONE })
                    WelcomeStep.DONE -> DoneStep(onEnter = onFinished)
                }
            }
            AsciiRule()
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun IntroStep(onStart: () -> Unit) {
    CenterColumn {
        UppercaseLabel("BIENVENIDO", color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(12.dp))
        Body(
            "Convierte lo que dices o escribes en tareas, eventos, sesiones y notas. " +
                "Se guardan en tu repositorio de GitHub.",
        )
        Spacer(Modifier.height(28.dp))
        CenteredButton("EMPEZAR", onClick = onStart)
    }
}

@Composable
private fun HowStep(title: String, lines: String, onBack: () -> Unit, onNext: () -> Unit) {
    CenterColumn {
        UppercaseLabel(title, color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(12.dp))
        Body(lines)
        Spacer(Modifier.height(28.dp))
        NavRow(onBack = onBack, onNext = onNext)
    }
}

@Composable
private fun ConnectStep(
    hasSession: Boolean,
    busy: Boolean,
    userCode: String,
    verificationUri: String,
    status: String,
    onConnect: () -> Unit,
    onBack: () -> Unit,
    onContinue: () -> Unit,
) {
    CenterColumn {
        UppercaseLabel("CONECTAR CON GITHUB", color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(12.dp))
        if (hasSession) {
            Body("${Ascii.TICK} Sesión iniciada. Ya puedes elegir tu repositorio.")
            Spacer(Modifier.height(24.dp))
            NavRow(onBack = onBack, onNext = onContinue)
        } else {
            Body(
                "Pulsa para autorizar PassPort en tu cuenta. Se abrirá el navegador con un código " +
                    "(lo copio al portapapeles); ahí pulsas «Authorize».",
            )
            Spacer(Modifier.height(24.dp))
            CenteredButton(
                if (busy) "CONECTANDO…" else "CONECTAR CON GITHUB",
                enabled = !busy,
                onClick = onConnect,
            )
            if (userCode.isNotBlank()) {
                Spacer(Modifier.height(16.dp))
                Text(
                    "código: $userCode",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                )
                if (verificationUri.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Body(verificationUri)
                }
            }
            if (status.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                Text(
                    status,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            Spacer(Modifier.height(20.dp))
            CenteredButton("ATRÁS", onClick = onBack)
        }
    }
}

@Composable
private fun RepoStep(
    loading: Boolean,
    creating: Boolean,
    error: String?,
    repos: List<GitHubAccountClient.RepoInfo>,
    newRepoName: String,
    onNewRepoName: (String) -> Unit,
    onPick: (GitHubAccountClient.RepoInfo) -> Unit,
    onCreate: () -> Unit,
    onRetry: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Spacer(Modifier.height(14.dp))
        UppercaseLabel("ELIGE TU REPOSITORIO", color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(6.dp))
        Text(
            "toca el repo que usa PASS, o crea uno nuevo",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))
        AsciiRule()
        Spacer(Modifier.height(8.dp))

        Box(Modifier.fillMaxWidth().weight(1f)) {
            when {
                loading -> CenterNote("CARGANDO…")
                error != null -> Column(
                    Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        "${Ascii.CROSS} $error",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(16.dp))
                    AsciiButton(label = "REINTENTAR", onClick = onRetry)
                }
                repos.isEmpty() -> CenterNote("NO TIENES REPOS · CREA UNO")
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    itemsIndexed(repos, key = { _, r -> r.fullName }) { i, r ->
                        RepoRow(r) { onPick(r) }
                        if (i < repos.lastIndex) {
                            Spacer(Modifier.height(10.dp))
                            AsciiRule()
                            Spacer(Modifier.height(10.dp))
                        }
                    }
                }
            }
        }

        AsciiRule()
        Spacer(Modifier.height(12.dp))
        UppercaseLabel("O CREA UNO NUEVO (PRIVADO)")
        Spacer(Modifier.height(4.dp))
        AsciiTextField(
            value = newRepoName,
            onValueChange = onNewRepoName,
            onSend = { onCreate() },
            prompt = "",
            placeholder = "passport-data",
            label = "nombre del repo nuevo",
            enabled = !creating,
        )
        Spacer(Modifier.height(8.dp))
        AsciiButton(
            label = if (creating) "CREANDO…" else "CREAR REPO PRIVADO",
            enabled = !creating && newRepoName.isNotBlank(),
            onClick = onCreate,
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun RepoRow(info: GitHubAccountClient.RepoInfo, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(role = Role.Button, onClickLabel = info.fullName, onClick = onClick)
            .padding(vertical = 4.dp),
    ) {
        Text(
            info.fullName,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            "${if (info.isPrivate) "privado" else "público"} ${Ascii.DOT} rama: ${info.defaultBranch}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ModelStep(onDone: () -> Unit) {
    var installed by remember { mutableStateOf<ModelSpec?>(null) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
    ) {
        UppercaseLabel("ACTIVAR IA (OPCIONAL)", color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(4.dp))
        Text(
            "necesaria para VOZ y CHAT · MANUAL funciona sin ella",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))
        ModelDownloadPanel(onInstalledChange = { installed = it })
        Spacer(Modifier.height(20.dp))
        AsciiRule()
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth()) {
            AsciiButton(
                label = if (installed != null) "MÁS TARDE" else "SALTAR POR AHORA",
                onClick = onDone,
                modifier = Modifier.align(Alignment.CenterStart),
            )
            if (installed != null) {
                AsciiButton(label = "ENTRAR", onClick = onDone, modifier = Modifier.align(Alignment.CenterEnd))
            }
        }
    }
}

@Composable
private fun DoneStep(onEnter: () -> Unit) {
    CenterColumn {
        Text(
            Ascii.TICK,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(8.dp))
        UppercaseLabel("LISTO", color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(12.dp))
        Body("Ya puedes empezar. Podrás cambiar la sesión y el repo cuando quieras en AJUSTES.")
        Spacer(Modifier.height(28.dp))
        CenteredButton("ENTRAR", onClick = onEnter)
    }
}

// ── helpers de layout/estética ───────────────────────────────────────────────

/** Columna centrada y scrollable (intro/cómo-funciona/connect/done), con aire. */
@Composable
private fun CenterColumn(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        content()
    }
}

/** Texto de cuerpo en gris secundario, centrado. */
@Composable
private fun Body(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

/** Nota centrada (CARGANDO / vacío), anunciada a TalkBack. */
@Composable
private fun CenterNote(label: String) {
    Box(
        Modifier.fillMaxSize().semantics { liveRegion = LiveRegionMode.Polite },
        contentAlignment = Alignment.Center,
    ) {
        UppercaseLabel(label)
    }
}

/** Fila de navegación atrás/siguiente. */
@Composable
private fun NavRow(onBack: () -> Unit, onNext: () -> Unit) {
    Box(Modifier.fillMaxWidth()) {
        AsciiButton(label = "ATRÁS", onClick = onBack, modifier = Modifier.align(Alignment.CenterStart))
        AsciiButton(label = "SIGUIENTE", onClick = onNext, modifier = Modifier.align(Alignment.CenterEnd))
    }
}

/** Botón único centrado. */
@Composable
private fun CenteredButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        AsciiButton(label = label, enabled = enabled, onClick = onClick)
    }
}
