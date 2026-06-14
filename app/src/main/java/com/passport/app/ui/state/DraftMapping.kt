package com.passport.app.ui.state

import com.passport.core.model.EventIntent
import com.passport.core.model.Intent
import com.passport.core.model.NoteIntent
import com.passport.core.model.NoteMode
import com.passport.core.model.SessionIntent
import com.passport.core.model.TaskIntent
import com.passport.core.util.SpanishDateResolver
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Conversión entre el borrador editable de la UI ([DraftIntent], fechas como TEXTO) y la
 * [Intent] del núcleo (con `LocalDateTime`). Es el `toIntent` que el resto del código anticipaba:
 * lo usan tanto la confirmación del CHAT (resumen editable) como el alta MANUAL, de modo que la
 * construcción/validación de intenciones vive en UN solo sitio y **reusa el resolutor determinista
 * de fechas** ([SpanishDateResolver]).
 *
 * Las fechas se renderizan en un formato canónico (`dd/MM/yyyy [a las HH:MM]`) que el resolutor
 * **vuelve a parsear** sin pérdida, de modo que un resumen sin editar se confirma igual y una fecha
 * editada se re-resuelve. Seguridad (§8.2): se valida aquí; los nombres de fichero/UUID los sigue
 * generando el núcleo, nunca este texto.
 */

/** Error de validación al construir una intención desde el borrador (campo faltante / fecha mala). */
class DraftException(message: String) : Exception(message)

/** Formatea la intención del LLM en un borrador editable (fechas → texto re-parseable). */
fun Intent.toDraft(zone: ZoneId): DraftIntent = when (this) {
    is TaskIntent -> DraftIntent(
        kind = DraftKind.TASK,
        title = title().orEmpty(),
        subjectName = subjectName().orEmpty(),
        dueLocal = renderDate(dueLocal(), withTime = true),
        confidence = confidence(),
    )
    is EventIntent -> DraftIntent(
        kind = DraftKind.EVENT,
        title = title().orEmpty(),
        subjectName = subjectName().orEmpty(),
        startLocal = renderDate(startLocal(), withTime = !allDay()),
        endLocal = endLocal()?.let { renderDate(it, withTime = true) }.orEmpty(),
        confidence = confidence(),
    )
    is NoteIntent -> DraftIntent(
        kind = DraftKind.NOTE,
        title = topic().orEmpty(),
        subjectName = subjectName().orEmpty(),
        body = body().orEmpty(),
        doubts = doubts().orEmpty(),
        noteMode = mode() ?: NoteMode.DICTATED,
        confidence = confidence(),
    )
    is SessionIntent -> DraftIntent(
        kind = DraftKind.SESSION,
        title = topic().orEmpty(),
        subjectName = subjectName().orEmpty(),
        startLocal = renderDate(startLocal(), withTime = true),
        plannedMin = plannedMin(),
        confidence = confidence(),
    )
}

/** Construye la [Intent] del núcleo desde el borrador (posiblemente editado). Lanza [DraftException]. */
fun DraftIntent.toIntent(zone: ZoneId): Intent {
    val today = LocalDate.now(zone)
    return when (kind) {
        DraftKind.TASK -> {
            val t = title.required("título")
            val subject = subjectName.required("asignatura")
            val r = resolveDate(dueLocal, today, "entrega")
            // Una tarea sin hora vence al final del día (23:59 local), como en el extractor del núcleo.
            val due = if (r.hasTime()) r.dateTime() else r.dateTime().toLocalDate().atTime(23, 59)
            TaskIntent(t, subject, due, confidence)
        }
        DraftKind.EVENT -> {
            val t = title.required("título")
            val r = resolveDate(startLocal, today, "inicio")
            val end = if (endLocal.isBlank()) null else resolveDate(endLocal, today, "fin").dateTime()
            EventIntent(t, subjectName.orNull(), r.dateTime(), end, !r.hasTime(), confidence)
        }
        DraftKind.NOTE -> {
            val topic = title.required("tema")
            val b = body.required("apuntes")
            NoteIntent(topic, subjectName.orNull(), b, noteMode, doubts.orNull(), confidence)
        }
        DraftKind.SESSION -> {
            val r = resolveDate(startLocal, today, "inicio")
            SessionIntent(subjectName.orNull(), title.orNull(), r.dateTime(), plannedMin, confidence)
        }
    }
}

/** Eco legible de una fecha resuelta: `20/06/2026 · 23:59`, o `… · día completo` si no traía hora. */
fun SpanishDateResolver.ResolvedDate.echo(): String {
    val d = dateTime()
    val date = "%02d/%02d/%04d".format(d.dayOfMonth, d.monthValue, d.year)
    return if (hasTime()) "%s · %02d:%02d".format(date, d.hour, d.minute) else "$date · día completo"
}

/** Formato canónico re-parseable por [SpanishDateResolver] (`dd/MM/yyyy` + opcional `a las HH:MM`). */
private fun renderDate(dt: LocalDateTime, withTime: Boolean): String {
    val date = "%02d/%02d/%04d".format(dt.dayOfMonth, dt.monthValue, dt.year)
    return if (withTime) "%s a las %02d:%02d".format(date, dt.hour, dt.minute) else date
}

private fun resolveDate(text: String, today: LocalDate, field: String): SpanishDateResolver.ResolvedDate {
    val r = SpanishDateResolver.resolve(text, today)
    if (!r.isPresent) {
        throw DraftException("Fecha no reconocida en \"$field\" (ej: 20/06/2026 a las 23:59)")
    }
    return r.get()
}

private fun String.required(field: String): String =
    trim().ifBlank { throw DraftException("Falta el campo \"$field\"") }

private fun String.orNull(): String? = trim().ifBlank { null }
