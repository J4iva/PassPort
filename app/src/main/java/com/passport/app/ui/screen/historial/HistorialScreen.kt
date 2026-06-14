package com.passport.app.ui.screen.historial

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.passport.app.git.GitHubRestClient
import com.passport.app.history.HistoryService
import com.passport.app.ui.ascii.Ascii
import com.passport.app.ui.ascii.AsciiButton
import com.passport.app.ui.ascii.AsciiRule
import com.passport.app.ui.theme.UppercaseLabel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Apartado **HISTORIAL** — panel **meramente informativo** que lista el historial de commits del
 * repo de sync configurado (el repo GitHub que la app de este dispositivo usa como buzón), leído vía
 * la REST API (solo lectura) a través de [HistoryService]. Estética del sistema: mono, monocromo,
 * mucho aire; cada commit muestra su mensaje (1ª línea) y, en gris, `sha · autor · fecha local`.
 *
 * Cuatro estados: CARGANDO · error (con REINTENTAR) · SIN COMMITS · lista. El token nunca se toca
 * aquí salvo a través de la ruta cifrada de [HistoryService]; los mensajes de error que llegan ya
 * vienen redactados (sin secretos).
 */
@Composable
fun HistorialScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val service = remember(context) { HistoryService(context.applicationContext) }
    var reloadKey by remember { mutableStateOf(0) }
    var ui by remember { mutableStateOf<HistorialUi>(HistorialUi.Loading) }

    LaunchedEffect(reloadKey) {
        ui = HistorialUi.Loading
        ui = try {
            HistorialUi.Ready(service.recent())
        } catch (e: Exception) {
            HistorialUi.Error(e.message ?: "No se pudo cargar el historial.")
        }
    }

    Column(modifier.fillMaxSize().padding(16.dp)) {
        Spacer(Modifier.height(8.dp))
        UppercaseLabel("HISTORIAL", color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(6.dp))
        Text(
            "commits del repo",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))
        AsciiRule()
        Spacer(Modifier.height(14.dp))

        when (val s = ui) {
            HistorialUi.Loading -> CenterNote("CARGANDO…")
            is HistorialUi.Error -> ErrorBlock(s.message) { reloadKey++ }
            is HistorialUi.Ready ->
                if (s.commits.isEmpty()) CenterNote("SIN COMMITS") else CommitList(s.commits)
        }
    }
}

/** Estado de la pantalla: cargando, error (mensaje seguro) o lista lista para pintar. */
private sealed interface HistorialUi {
    data object Loading : HistorialUi
    data class Error(val message: String) : HistorialUi
    data class Ready(val commits: List<GitHubRestClient.CommitInfo>) : HistorialUi
}

@Composable
private fun ColumnScope.CommitList(commits: List<GitHubRestClient.CommitInfo>) {
    LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
        itemsIndexed(commits, key = { _, c -> c.sha }) { i, c ->
            CommitRow(c)
            if (i < commits.lastIndex) {
                Spacer(Modifier.height(12.dp))
                AsciiRule()
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun CommitRow(c: GitHubRestClient.CommitInfo) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            firstLine(c.message),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(4.dp))
        // Une solo las partes presentes (autor/fecha pueden faltar) → sin separadores colgando.
        val meta = listOf(shortSha(c.sha), c.author, formatDate(c.dateIso))
            .filter { it.isNotBlank() }
            .joinToString(" ${Ascii.DOT} ")
        Text(
            meta,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Nota centrada (CARGANDO / SIN COMMITS), anunciada a TalkBack como región viva. */
@Composable
private fun ColumnScope.CenterNote(label: String) {
    Box(
        Modifier.fillMaxWidth().weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
        contentAlignment = Alignment.Center,
    ) {
        UppercaseLabel(label)
    }
}

@Composable
private fun ColumnScope.ErrorBlock(message: String, onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().weight(1f),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            "${Ascii.CROSS} $message",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        AsciiButton(label = "REINTENTAR", onClick = onRetry)
    }
}

/** 1ª línea del mensaje del commit (el resto es cuerpo extendido); vacío → marcador. */
private fun firstLine(msg: String): String =
    msg.lineSequence().firstOrNull()?.trim().orEmpty().ifBlank { "(sin mensaje)" }

private fun shortSha(sha: String): String = sha.take(7)

/** ISO-8601 UTC de GitHub → `dd/MM/yyyy HH:mm` en la zona del dispositivo; si no parsea, crudo. */
private fun formatDate(iso: String): String = runCatching {
    Instant.parse(iso).atZone(ZoneId.systemDefault()).format(DATE_FMT)
}.getOrDefault(iso)

private val DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
