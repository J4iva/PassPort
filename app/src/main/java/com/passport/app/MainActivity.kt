package com.passport.app

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.passport.core.model.TaskIntent
import com.passport.core.service.PassportService
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.stream.Collectors

/**
 * Incremento 6.0 — prueba de reuso del core on-device.
 *
 * Pantalla con un botón que construye `PassportService` con un `InMemoryGitGateway` y aplica
 * un `TaskIntent` hardcodeado. Si funciona, demuestra que el negocio de `passport-core`
 * (records, sealed, pattern-matching, `java.time`, `java.nio.file` vía desugaring) corre en
 * Android y que los writers escriben ficheros reales en el dispositivo.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    CoreSmokeTest()
                }
            }
        }
    }
}

@Composable
fun CoreSmokeTest() {
    var output by remember {
        mutableStateOf("Pulsa el botón para probar passport-core on-device.")
    }
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("PassPort — prueba de reuso del core", style = MaterialTheme.typography.titleLarge)
        Button(onClick = {
            output = "Ejecutando…"
            val worktree = context.cacheDir.toPath().resolve("passport-worktree")
            Thread { output = runSmokeTest(worktree) }.start()
        }) {
            Text("Probar core (crear tarea)")
        }
        Text(output, style = MaterialTheme.typography.bodySmall)
    }
}

/** Ejecuta el core contra un worktree local y devuelve un informe legible. Fuera del hilo de UI. */
private fun runSmokeTest(worktree: Path): String {
    return try {
        val gateway = InMemoryGitGateway(worktree)
        val service = PassportService(gateway, ZoneId.systemDefault())
        val intent = TaskIntent(
            "Probar el core en Android",
            "Pruebas",
            LocalDateTime.now().plusDays(1),
            0.95
        )
        val outcome = service.apply(intent)
        val files = Files.walk(worktree).use { stream ->
            stream
                .filter { Files.isRegularFile(it) }
                .map { worktree.relativize(it).toString().replace('\\', '/') }
                .sorted()
                .collect(Collectors.joining("\n  "))
        }
        val msg = "OK ✅\nOutcome: $outcome\n\nFicheros creados en cacheDir:\n  $files"
        Log.i("PassPortSmoke", msg)
        msg
    } catch (t: Throwable) {
        val trace = t.stackTrace.take(10).joinToString("\n") { "  at $it" }
        val msg = "FALLO ❌\n${t.javaClass.name}: ${t.message}\n$trace"
        Log.e("PassPortSmoke", msg, t)
        msg
    }
}
