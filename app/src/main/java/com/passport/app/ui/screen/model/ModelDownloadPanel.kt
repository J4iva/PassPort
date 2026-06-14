package com.passport.app.ui.screen.model

import android.Manifest
import android.app.DownloadManager
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.core.content.ContextCompat
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.passport.app.AppPrefs
import com.passport.app.llm.ModelCatalog
import com.passport.app.llm.ModelManager
import com.passport.app.llm.ModelSpec
import com.passport.app.ui.ascii.Ascii
import com.passport.app.ui.ascii.AsciiButton
import com.passport.app.ui.ascii.AsciiRule
import com.passport.app.ui.theme.UppercaseLabel
import java.util.Locale

/**
 * Panel reutilizable para descargar/gestionar el modelo de IA on-device. Lo usan el WELCOME y
 * AJUSTES. Estados: instalado (✓ + cambiar/borrar) · selección (E2B por defecto / LITE) · descargando
 * (barra ASCII + cancelar) · verificando · error (reintentar). La descarga la hace el sistema
 * (DownloadManager), así que sobrevive a salir de la pantalla; al volver, el panel reengancha el
 * progreso desde [AppPrefs.pendingDownloadId].
 *
 * [onInstalledChange] notifica cuando cambia el modelo instalado (para que el welcome avance, etc.).
 */
@Composable
fun ModelDownloadPanel(
    modifier: Modifier = Modifier,
    onInstalledChange: (ModelSpec?) -> Unit = {},
) {
    val context = LocalContext.current
    val prefs = remember(context) { AppPrefs(context) }
    val manager = remember(context) { ModelManager(context.applicationContext) }

    var installed by remember { mutableStateOf(manager.installedModel()) }
    var selectedId by rememberSaveable { mutableStateOf(ModelCatalog.all.first().id) }
    var allowMobile by rememberSaveable { mutableStateOf(false) }
    var downloadId by rememberSaveable { mutableStateOf(prefs.pendingDownloadId) }
    var downloadingId by rememberSaveable { mutableStateOf(prefs.pendingModelId ?: ModelCatalog.all.first().id) }
    var progress by remember { mutableStateOf<ModelManager.Progress?>(null) }
    var verifying by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val selected = ModelCatalog.byId(selectedId) ?: ModelCatalog.all.first()
    val downloadingSpec = ModelCatalog.byId(downloadingId) ?: ModelCatalog.all.first()

    // Permiso de notificación (Android 13+) para la barra de progreso del sistema. La descarga
    // funciona aunque se deniegue; solo se pierde la notificación.
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    // Sigue una descarga en curso (también al reenganchar tras volver a la pantalla).
    LaunchedEffect(downloadId) {
        if (downloadId < 0) return@LaunchedEffect
        while (downloadId >= 0) {
            val q = manager.query(downloadId)
            if (q == null) { // el registro ya no existe
                downloadId = -1L; progress = null; break
            }
            progress = q
            if (q.status == DownloadManager.STATUS_SUCCESSFUL) {
                verifying = true
                val err = manager.finalize(downloadingSpec)
                verifying = false
                if (err == null) {
                    installed = manager.installedModel()
                    onInstalledChange(installed)
                } else {
                    error = err
                }
                downloadId = -1L; progress = null; break
            }
            if (q.status == DownloadManager.STATUS_FAILED) {
                manager.cancel(downloadId)
                error = "La descarga falló. Comprueba tu conexión y reinténtalo."
                downloadId = -1L; progress = null; break
            }
            kotlinx.coroutines.delay(600)
        }
    }

    Column(modifier.fillMaxWidth()) {
        when {
            downloadId >= 0 || verifying -> DownloadingState(
                spec = downloadingSpec,
                progress = progress,
                verifying = verifying,
                onCancel = {
                    manager.cancel(downloadId)
                    downloadId = -1L; progress = null
                },
            )
            installed != null -> InstalledState(
                spec = installed!!,
                onChange = { installed = null }, // vuelve al selector para descargar otro
                onDelete = {
                    manager.delete(installed!!)
                    installed = null
                    onInstalledChange(null)
                },
            )
            else -> PickState(
                selected = selected,
                allowMobile = allowMobile,
                error = error,
                hasSpace = manager.hasSpaceFor(selected),
                onSelect = { selectedId = it.id; error = null },
                onAllowMobile = { allowMobile = it },
                onDownload = {
                    error = null
                    if (Build.VERSION.SDK_INT >= 33 &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                        PackageManager.PERMISSION_GRANTED
                    ) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    downloadingId = selected.id
                    downloadId = manager.startDownload(selected, allowMobile)
                },
            )
        }
    }
}

@Composable
private fun PickState(
    selected: ModelSpec,
    allowMobile: Boolean,
    error: String?,
    hasSpace: Boolean,
    onSelect: (ModelSpec) -> Unit,
    onAllowMobile: (Boolean) -> Unit,
    onDownload: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            "Para entender tu voz y tu texto, PassPort usa un modelo de IA que corre en tu móvil. " +
                "Descárgalo una vez. (MANUAL funciona sin él.)",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))
        ModelCatalog.all.forEach { spec ->
            ModelOption(spec = spec, selected = spec.id == selected.id, onClick = { onSelect(spec) })
            Spacer(Modifier.height(6.dp))
        }
        Spacer(Modifier.height(6.dp))
        // Solo-WiFi por defecto; el usuario puede permitir datos móviles (aviso de consumo).
        ToggleRow(
            label = if (allowMobile) "Datos móviles permitidos" else "Solo por WiFi",
            on = allowMobile,
            onToggle = { onAllowMobile(!allowMobile) },
        )
        Spacer(Modifier.height(10.dp))
        when {
            !selected.configured -> StatusText("${Ascii.DOT} descarga no configurada para este modelo")
            !hasSpace -> StatusText("${Ascii.CROSS} no hay espacio suficiente para ${selected.approxSize}")
            else -> {}
        }
        AsciiButton(
            label = "DESCARGAR ${selected.approxSize}",
            enabled = selected.configured && hasSpace,
            onClick = onDownload,
        )
        error?.let {
            Spacer(Modifier.height(6.dp))
            StatusText("${Ascii.CROSS} $it")
        }
    }
}

@Composable
private fun ModelOption(spec: ModelSpec, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(role = Role.RadioButton, onClickLabel = spec.displayName, onClick = onClick)
            .padding(vertical = 4.dp),
    ) {
        Text(
            text = if (selected) "${Ascii.DOT} ${spec.displayName}" else "  ${spec.displayName}",
            style = MaterialTheme.typography.bodyLarge,
            color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "${spec.tagline} ${Ascii.DOT} ${spec.approxSize}" + if (!spec.configured) " ${Ascii.DOT} (no disponible)" else "",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DownloadingState(
    spec: ModelSpec,
    progress: ModelManager.Progress?,
    verifying: Boolean,
    onCancel: () -> Unit,
) {
    val paused = !verifying && progress?.status == DownloadManager.STATUS_PAUSED
    val total = progress?.total ?: 0L
    val done = progress?.downloaded ?: 0L
    val frac = if (total > 0L) (done.toDouble() / total).coerceIn(0.0, 1.0) else 0.0
    Column(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
        UppercaseLabel(
            when {
                verifying -> "VERIFICANDO…"
                paused -> "EN PAUSA"
                else -> "DESCARGANDO ${spec.displayName}"
            },
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = if (verifying) asciiBar(1.0) + " comprobando integridad…"
            else asciiBar(frac) + "  " + (if (total > 0L) "${pct(frac)}%" else "…"),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground,
            // El arte ASCII de la barra confunde a TalkBack → descripción limpia.
            modifier = Modifier.clearAndSetSemantics {
                contentDescription = when {
                    verifying -> "Verificando el modelo"
                    total > 0L -> "Descargando, ${pct(frac)} por ciento"
                    else -> "Descargando"
                }
            },
        )
        if (!verifying && total > 0L) {
            Spacer(Modifier.height(4.dp))
            StatusText("${fmtBytes(done)} / ${fmtBytes(total)}")
        }
        if (paused) {
            Spacer(Modifier.height(4.dp))
            StatusText("${Ascii.DOT} en pausa · esperando WiFi/conexión")
        }
        if (!verifying) {
            Spacer(Modifier.height(8.dp))
            StatusText("Puedes salir de esta pantalla; la descarga sigue en segundo plano.")
            Spacer(Modifier.height(6.dp))
            AsciiButton(label = "CANCELAR", onClick = onCancel)
        }
    }
}

@Composable
private fun InstalledState(spec: ModelSpec, onChange: () -> Unit, onDelete: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        StatusText("${Ascii.TICK} IA activada · ${spec.displayName}")
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AsciiButton(label = "CAMBIAR MODELO", onClick = onChange)
            AsciiButton(label = "BORRAR", onClick = onDelete)
        }
    }
}

@Composable
private fun ToggleRow(label: String, on: Boolean, onToggle: () -> Unit) {
    Text(
        text = (if (on) "[x] " else "[ ] ") + label,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable(role = Role.Checkbox, onClickLabel = label, onClick = onToggle)
            .padding(vertical = 4.dp),
    )
}

@Composable
private fun StatusText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Start,
    )
}

/** Barra de progreso en texto, estilo terminal: `[██████····]`. */
private fun asciiBar(frac: Double, width: Int = 18): String {
    val filled = (frac * width).toInt().coerceIn(0, width)
    return "[" + "█".repeat(filled) + Ascii.DOT.repeat(width - filled) + "]"
}

private fun pct(frac: Double): Int = (frac * 100).toInt().coerceIn(0, 100)

private fun fmtBytes(b: Long): String {
    if (b <= 0L) return ""
    val gb = b / 1024.0 / 1024.0 / 1024.0
    if (gb >= 1.0) return String.format(Locale.ROOT, "%.1f GB", gb)
    val mb = b / 1024.0 / 1024.0
    return String.format(Locale.ROOT, "%.0f MB", mb)
}
