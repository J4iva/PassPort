package com.passport.core.model;

import com.google.gson.JsonObject;
import com.passport.core.util.Uuids;

/**
 * Registro de evento → {@code data/events/<id>.json} (§5.3 del doc).
 *
 * <p>Una TAREA es un evento cuyo {@code title} empieza por {@code "[T] "} (§6.2).
 * NO se incluyen {@code provider}, {@code external_id} ni {@code etag}: PASS fuerza
 * {@code provider='local'} al importar; un escritor externo nunca debe tocarlos.
 */
public record EventRecord(
        String id,
        String title,
        String description,
        String startUtc,
        String endUtc,
        boolean allDay,
        String rrule,
        String subjectId,
        String sourceSessionId,
        String updatedAt) {

    /** Prefijo que marca un evento como tarea en PASS (visible también en Google Calendar). */
    public static final String TASK_PREFIX = "[T] ";

    /**
     * Construye una TAREA: añade el prefijo {@code [T] } si falta, fija
     * {@code start=end=}fecha de entrega, sin recurrencia ni sesión origen.
     *
     * @param rawTitle  título tal cual (sin prefijo); el prefijo lo pone el código.
     * @param subjectId UUID de la asignatura (las tareas DEBEN llevarla, §6.2).
     * @param dueUtc    fecha de entrega ya en UTC ISO.
     * @param updatedAt reloj LWW = ahora en UTC.
     */
    public static EventRecord task(String rawTitle, String subjectId, String dueUtc, String updatedAt) {
        String stripped = rawTitle.strip();
        String title = stripped.startsWith(TASK_PREFIX) ? stripped : TASK_PREFIX + stripped;
        return new EventRecord(
                Uuids.newId(), title, "", dueUtc, dueUtc, false, "", subjectId, null, updatedAt);
    }

    /** Construye un EVENTO normal (§6.4): sin prefijo {@code [T]}, con inicio y fin. */
    public static EventRecord event(String title, String subjectId, String startUtc, String endUtc,
                                    boolean allDay, String updatedAt) {
        return new EventRecord(
                Uuids.newId(), title.strip(), "", startUtc, endUtc, allDay, "", subjectId, null, updatedAt);
    }

    /**
     * Construye el evento de planificación de una sesión (§6.3): enlaza con la sesión por
     * {@code source_session_id}. El id (del evento) lo genera el código; léelo con {@link #id()}.
     */
    public static EventRecord sessionEvent(String title, String subjectId, String startUtc, String endUtc,
                                           String sourceSessionId, String updatedAt) {
        return new EventRecord(
                Uuids.newId(), title.strip(), "", startUtc, endUtc, false, "", subjectId, sourceSessionId, updatedAt);
    }

    /** Serializa al JSON EXACTO que importa PASS. Campos opcionales nulos se omiten. */
    public JsonObject toJson() {
        JsonObject o = new JsonObject();
        o.addProperty("id", id);
        o.addProperty("title", title);
        o.addProperty("description", description == null ? "" : description);
        o.addProperty("start_utc", startUtc);
        o.addProperty("end_utc", endUtc);
        o.addProperty("all_day", allDay);
        o.addProperty("rrule", rrule == null ? "" : rrule);
        if (subjectId != null && !subjectId.isBlank()) {
            o.addProperty("subject_id", subjectId);
        }
        if (sourceSessionId != null && !sourceSessionId.isBlank()) {
            o.addProperty("source_session_id", sourceSessionId);
        }
        o.addProperty("updated_at", updatedAt);
        return o;
    }
}
