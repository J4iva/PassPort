package com.passport.app.ui.screen.flow

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.passport.app.ui.ascii.AsciiRule
import com.passport.app.ui.ascii.AsciiTextField
import com.passport.app.ui.ascii.AsciiTickCross
import com.passport.app.ui.state.DraftIntent
import com.passport.app.ui.state.DraftKind
import com.passport.app.ui.state.echo
import com.passport.app.ui.theme.UppercaseLabel
import com.passport.core.util.SpanishDateResolver
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * Resumen editable de la intención (los 4 tipos) + tick/cruz. Cada campo es editable: al confirmar,
 * [DraftIntent.toIntent] reconstruye la intención desde lo editado (re-parseando las fechas con el
 * resolutor determinista). Editar un campo no reanima (el draft es State aparte del discriminante de
 * fase; AnimatedContent usa contentKey por clase).
 */
@Composable
fun SummaryScreen(
    draft: DraftIntent,
    onEdit: (DraftIntent) -> Unit,
    onTick: () -> Unit,
    onCross: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val today = remember { LocalDate.now(ZoneId.systemDefault()) }
    Column(modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(8.dp))
        UppercaseLabel(kindLabel(draft.kind), color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(6.dp))
        AsciiRule()
        Spacer(Modifier.height(10.dp))
        Text(
            "toca un campo para editar",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))

        when (draft.kind) {
            DraftKind.TASK -> {
                FieldRow("TÍTULO", draft.title) { onEdit(draft.copy(title = it)) }
                FieldRow("ASIGNATURA", draft.subjectName) { onEdit(draft.copy(subjectName = it)) }
                FieldRow("ENTREGA", draft.dueLocal, today = today) { onEdit(draft.copy(dueLocal = it)) }
            }
            DraftKind.EVENT -> {
                FieldRow("TÍTULO", draft.title) { onEdit(draft.copy(title = it)) }
                FieldRow("ASIGNATURA", draft.subjectName) { onEdit(draft.copy(subjectName = it)) }
                FieldRow("INICIO", draft.startLocal, today = today) { onEdit(draft.copy(startLocal = it)) }
                FieldRow("FIN", draft.endLocal, today = today) { onEdit(draft.copy(endLocal = it)) }
            }
            DraftKind.NOTE -> {
                FieldRow("TEMA", draft.title) { onEdit(draft.copy(title = it)) }
                FieldRow("ASIGNATURA", draft.subjectName) { onEdit(draft.copy(subjectName = it)) }
                FieldRow("APUNTES", draft.body) { onEdit(draft.copy(body = it)) }
                FieldRow("DUDAS", draft.doubts) { onEdit(draft.copy(doubts = it)) }
            }
            DraftKind.SESSION -> {
                FieldRow("ASIGNATURA", draft.subjectName) { onEdit(draft.copy(subjectName = it)) }
                FieldRow("TEMA", draft.title) { onEdit(draft.copy(title = it)) }
                FieldRow("INICIO", draft.startLocal, today = today) { onEdit(draft.copy(startLocal = it)) }
                FieldRow(
                    "MINUTOS",
                    if (draft.plannedMin > 0) draft.plannedMin.toString() else "",
                ) { onEdit(draft.copy(plannedMin = it.trim().toIntOrNull() ?: 0)) }
            }
        }

        Spacer(Modifier.height(8.dp))
        ConfidenceBar(draft.confidence)

        Spacer(Modifier.height(24.dp))
        AsciiRule()
        Spacer(Modifier.height(18.dp))
        AsciiTickCross(onTick = onTick, onCross = onCross)
        Spacer(Modifier.height(8.dp))
    }
}

private fun kindLabel(k: DraftKind): String = when (k) {
    DraftKind.TASK -> "TAREA"
    DraftKind.EVENT -> "EVENTO"
    DraftKind.NOTE -> "NOTA"
    DraftKind.SESSION -> "SESIÓN"
}

/** Fila de campo editable; si se pasa [today] (campo de fecha) muestra el eco de la fecha resuelta. */
@Composable
private fun FieldRow(label: String, value: String, today: LocalDate? = null, onChange: (String) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        UppercaseLabel(label)
        Spacer(Modifier.height(2.dp))
        AsciiTextField(value = value, onValueChange = onChange, onSend = {}, prompt = "", label = label)
        if (today != null && value.isNotBlank()) {
            val resolved = SpanishDateResolver.resolve(value, today)
            Text(
                if (resolved.isPresent) "→ " + resolved.get().echo()
                else "→ fecha no reconocida (ej: 20/06/2026 a las 23:59)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Spacer(Modifier.height(4.dp))
        AsciiRule() // subraya el campo → señal de que es editable (metáfora de campo de entrada)
        Spacer(Modifier.height(14.dp))
    }
}

@Composable
private fun ConfidenceBar(c: Double) {
    val ink = MaterialTheme.colorScheme.onBackground
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    val filled = (c * 10).roundToInt().coerceIn(0, 10)
    val pct = (c * 100).roundToInt()
    // Barra de bloques macizos: lleno en tinta, vacío en gris (sin shade-blocks ░▒▓).
    val bar = buildAnnotatedString {
        withStyle(SpanStyle(color = ink)) { append("█".repeat(filled)) }
        withStyle(SpanStyle(color = grey)) { append("█".repeat(10 - filled)) }
    }
    Column(Modifier.fillMaxWidth()) {
        UppercaseLabel("CONFIANZA")
        Spacer(Modifier.height(2.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.semantics { contentDescription = "Confianza $pct por ciento" },
        ) {
            Text(bar, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.clearAndSetSemantics {})
            Spacer(Modifier.width(10.dp))
            Text("$pct%", style = MaterialTheme.typography.labelSmall, color = grey, modifier = Modifier.clearAndSetSemantics {})
        }
    }
}
