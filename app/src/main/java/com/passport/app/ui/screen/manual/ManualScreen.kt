package com.passport.app.ui.screen.manual

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.passport.app.intent.IntentService
import com.passport.app.ui.ascii.Ascii
import com.passport.app.ui.ascii.AsciiRule
import com.passport.app.ui.ascii.AsciiTextField
import com.passport.app.ui.ascii.AsciiTickCross
import com.passport.app.ui.state.DraftIntent
import com.passport.app.ui.state.DraftKind
import com.passport.app.ui.state.echo
import com.passport.app.ui.state.toIntent
import com.passport.app.ui.theme.UppercaseLabel
import com.passport.core.model.NoteMode
import com.passport.core.util.SpanishDateResolver
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

/**
 * Panel MANUAL: alta **a mano**, eligiendo el tipo (tarea · evento · nota · sesión) y rellenando los
 * campos uno a uno, **sin pasar por el LLM** (la vía rápida cuando ya sabes qué crear). Es la
 * contrapartida de VOZ/CHAT (que infieren con la IA).
 *
 * Real: al "crear" valida, construye la intención con el mismo conversor que el chat
 * ([DraftIntent.toIntent], que re-parsea las fechas con [SpanishDateResolver]) y la sube al repo vía
 * [IntentService]. Si la subida falla, el formulario **conserva lo escrito** y muestra el error.
 */
@Composable
fun ManualScreen(service: IntentService, modifier: Modifier = Modifier) {
    var kind by remember { mutableStateOf<DraftKind?>(null) }
    var created by remember { mutableStateOf(false) }

    when {
        created -> CreatedFlash(modifier) { created = false; kind = null }
        kind == null -> TypePicker(modifier) { kind = it }
        else -> ManualForm(
            kind = kind!!,
            service = service,
            modifier = modifier,
            onBack = { kind = null },
            onCreated = { created = true },
        )
    }
}

@Composable
private fun TypePicker(modifier: Modifier = Modifier, onPick: (DraftKind) -> Unit) {
    Column(
        modifier.fillMaxSize().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        UppercaseLabel("MANUAL", color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(6.dp))
        Text(
            "crea a mano",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(28.dp))
        PickButton("TAREA") { onPick(DraftKind.TASK) }
        PickButton("EVENTO") { onPick(DraftKind.EVENT) }
        PickButton("NOTA") { onPick(DraftKind.NOTE) }
        PickButton("SESIÓN") { onPick(DraftKind.SESSION) }
    }
}

@Composable
private fun ManualForm(
    kind: DraftKind,
    service: IntentService,
    modifier: Modifier = Modifier,
    onBack: () -> Unit,
    onCreated: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val zone = remember { ZoneId.systemDefault() }
    val today = remember { LocalDate.now(zone) }

    var title by remember(kind) { mutableStateOf("") }     // título / tema
    var subject by remember(kind) { mutableStateOf("") }   // asignatura
    var date1 by remember(kind) { mutableStateOf("") }     // entrega / inicio
    var date2 by remember(kind) { mutableStateOf("") }     // fin (evento)
    var body by remember(kind) { mutableStateOf("") }      // apuntes (nota)
    var doubts by remember(kind) { mutableStateOf("") }    // dudas (nota)
    var minutes by remember(kind) { mutableStateOf("") }   // minutos (sesión)
    var error by remember(kind) { mutableStateOf<String?>(null) }
    var applying by remember(kind) { mutableStateOf(false) }

    Column(
        modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
    ) {
        Spacer(Modifier.height(8.dp))
        UppercaseLabel(kindLabel(kind), color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(6.dp))
        AsciiRule()
        Spacer(Modifier.height(10.dp))
        Text(
            "rellena y crea · sin IA",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))

        when (kind) {
            DraftKind.TASK -> {
                FieldRow("TÍTULO", title, { title = it }, placeholder = "p. ej. entregar práctica 3")
                FieldRow("ASIGNATURA", subject, { subject = it }, placeholder = "p. ej. Cálculo")
                FieldRow("ENTREGA", date1, { date1 = it }, placeholder = "viernes a las 23:59", today = today)
            }
            DraftKind.EVENT -> {
                FieldRow("TÍTULO", title, { title = it }, placeholder = "p. ej. examen parcial")
                FieldRow("ASIGNATURA", subject, { subject = it }, placeholder = "opcional")
                FieldRow("INICIO", date1, { date1 = it }, placeholder = "20/06 a las 9", today = today)
                FieldRow("FIN", date2, { date2 = it }, placeholder = "opcional", today = today)
            }
            DraftKind.NOTE -> {
                FieldRow("TEMA", title, { title = it }, placeholder = "p. ej. integración por partes")
                FieldRow("ASIGNATURA", subject, { subject = it }, placeholder = "opcional")
                FieldRow("APUNTES", body, { body = it }, placeholder = "escribe los apuntes")
                FieldRow("DUDAS", doubts, { doubts = it }, placeholder = "opcional")
            }
            DraftKind.SESSION -> {
                FieldRow("ASIGNATURA", subject, { subject = it }, placeholder = "opcional")
                FieldRow("TEMA", title, { title = it }, placeholder = "opcional")
                FieldRow("INICIO", date1, { date1 = it }, placeholder = "mañana a las 17", today = today)
                FieldRow("MINUTOS", minutes, { minutes = it }, placeholder = "p. ej. 50")
            }
        }

        error?.let {
            Text(
                "✗ $it",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(8.dp))
        }
        if (applying) {
            Text(
                "creando y subiendo…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            Spacer(Modifier.height(8.dp))
        }

        Spacer(Modifier.height(16.dp))
        AsciiRule()
        Spacer(Modifier.height(18.dp))
        AsciiTickCross(
            onTick = {
                if (applying) return@AsciiTickCross
                val e = validate(kind, title, subject, date1, date2, body, minutes, today)
                if (e != null) {
                    error = e
                    return@AsciiTickCross
                }
                error = null
                applying = true
                scope.launch {
                    try {
                        val draft = buildDraft(kind, title, subject, date1, date2, body, doubts, minutes)
                        service.apply(draft.toIntent(zone))
                        applying = false
                        onCreated()
                    } catch (ex: Exception) {
                        applying = false
                        error = ex.message ?: "No se pudo crear. Inténtalo de nuevo."
                    }
                }
            },
            onCross = onBack,
            tickLabel = "crear",
            crossLabel = "volver",
        )
        Spacer(Modifier.height(8.dp))
    }
}

/** Empaqueta el formulario en un [DraftIntent] (las fechas van como texto; las re-parsea `toIntent`). */
private fun buildDraft(
    kind: DraftKind,
    title: String,
    subject: String,
    date1: String,
    date2: String,
    body: String,
    doubts: String,
    minutes: String,
): DraftIntent = when (kind) {
    DraftKind.TASK -> DraftIntent(
        kind = DraftKind.TASK, title = title, subjectName = subject, dueLocal = date1, confidence = 1.0,
    )
    DraftKind.EVENT -> DraftIntent(
        kind = DraftKind.EVENT, title = title, subjectName = subject,
        startLocal = date1, endLocal = date2, confidence = 1.0,
    )
    DraftKind.NOTE -> DraftIntent(
        kind = DraftKind.NOTE, title = title, subjectName = subject,
        body = body, doubts = doubts, noteMode = NoteMode.DICTATED, confidence = 1.0,
    )
    DraftKind.SESSION -> DraftIntent(
        kind = DraftKind.SESSION, title = title, subjectName = subject,
        startLocal = date1, plannedMin = minutes.trim().toIntOrNull() ?: 0, confidence = 1.0,
    )
}

/** Fila de campo: etiqueta + campo terminal + (si es fecha) eco de la fecha resuelta + regla. */
@Composable
private fun FieldRow(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    placeholder: String = "",
    today: LocalDate? = null,
) {
    Column(Modifier.fillMaxWidth()) {
        UppercaseLabel(label)
        Spacer(Modifier.height(2.dp))
        AsciiTextField(value = value, onValueChange = onChange, onSend = {}, prompt = "", placeholder = placeholder, label = label)
        if (today != null && value.isNotBlank()) {
            val resolved = SpanishDateResolver.resolve(value, today)
            Text(
                if (resolved.isPresent) "→ " + resolved.get().echo()
                else "→ fecha no reconocida (ej: viernes a las 23:59 · 20/06 · mañana)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Spacer(Modifier.height(4.dp))
        AsciiRule()
        Spacer(Modifier.height(14.dp))
    }
}

@Composable
private fun CreatedFlash(modifier: Modifier = Modifier, onDone: () -> Unit) {
    LaunchedEffect(Unit) {
        delay(850)
        onDone()
    }
    Box(
        modifier.fillMaxSize().semantics {
            liveRegion = LiveRegionMode.Polite
            contentDescription = "Creado"
        },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                Ascii.TICK,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.clearAndSetSemantics {},
            )
            Spacer(Modifier.height(8.dp))
            UppercaseLabel("CREADO", modifier = Modifier.clearAndSetSemantics {})
        }
    }
}

/**
 * Botón del selector estilo terminal `[  TAREA  ]`: ancho fijo (la etiqueta se centra rellenando con
 * espacios sobre la mono), para que los corchetes queden **alineados** entre los 4 y el texto
 * **centrado**. Sin flecha. Accionable (≥48 dp, role=Button con su etiqueta limpia).
 */
@Composable
private fun PickButton(label: String, onClick: () -> Unit) {
    Text(
        text = "[ " + centerLabel(label) + " ]",
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 6.dp),
    )
}

/** Centra [label] en un ancho fijo rellenando con espacios (mono → corchetes alineados entre botones). */
private fun centerLabel(label: String, width: Int = 8): String {
    if (label.length >= width) return label
    val total = width - label.length
    val left = total / 2
    return " ".repeat(left) + label + " ".repeat(total - left)
}

private fun kindLabel(k: DraftKind): String = when (k) {
    DraftKind.TASK -> "TAREA"
    DraftKind.EVENT -> "EVENTO"
    DraftKind.NOTE -> "NOTA"
    DraftKind.SESSION -> "SESIÓN"
}

/** Devuelve el primer error de validación (texto a mostrar) o `null` si el formulario es válido. */
private fun validate(
    kind: DraftKind,
    title: String,
    subject: String,
    date1: String,
    date2: String,
    body: String,
    minutes: String,
    today: LocalDate,
): String? {
    fun required(v: String, name: String): String? = if (v.isBlank()) "Falta: $name" else null
    fun dateOk(v: String, name: String): String? =
        if (!SpanishDateResolver.resolve(v, today).isPresent) "Fecha no reconocida: $name" else null

    return when (kind) {
        DraftKind.TASK ->
            required(title, "título") ?: required(subject, "asignatura")
                ?: required(date1, "entrega") ?: dateOk(date1, "entrega")
        DraftKind.EVENT ->
            required(title, "título") ?: required(date1, "inicio") ?: dateOk(date1, "inicio")
                ?: if (date2.isNotBlank()) dateOk(date2, "fin") else null
        DraftKind.NOTE ->
            required(title, "tema") ?: required(body, "apuntes")
        DraftKind.SESSION ->
            required(date1, "inicio") ?: dateOk(date1, "inicio") ?: minutesError(minutes)
    }
}

private fun minutesError(v: String): String? {
    if (v.isBlank()) return null // vacío → el writer aplica el valor por defecto
    val n = v.trim().toIntOrNull() ?: return "Minutos: pon un número entero"
    return if (n < 0) "Minutos: no puede ser negativo" else null
}
