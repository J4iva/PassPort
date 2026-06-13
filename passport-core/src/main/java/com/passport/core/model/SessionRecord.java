package com.passport.core.model;

import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

/**
 * Registro de sesión de estudio → {@code data/sessions/<id>.json} (§5.4 del doc).
 *
 * <p>PassPort crea sesiones {@code planned}. No escribe los campos de reanudación interna de
 * PASS ({@code resume_phase_*}). {@code strategy_id} va {@code null} (sesión libre): las
 * estrategias builtin usan UUIDs deterministas que PassPort no conoce (§6.3).
 */
public record SessionRecord(
        String id,
        String subjectId,
        String strategyId,
        String topic,
        int plannedMin,
        int actualSec,
        String startedAt,
        String endedAt,
        String status,
        String eventId,
        String updatedAt) {

    public static final String STATUS_PLANNED = "planned";

    /** Construye una sesión planificada enlazada a un evento de calendario. */
    public static SessionRecord planned(String id, String subjectId, String topic, int plannedMin,
                                        String startedAt, String eventId, String updatedAt) {
        return new SessionRecord(
                id, subjectId, null, topic == null ? "" : topic.strip(),
                plannedMin, 0, startedAt, "", STATUS_PLANNED, eventId, updatedAt);
    }

    /** Serializa al JSON EXACTO que importa PASS. */
    public JsonObject toJson() {
        JsonObject o = new JsonObject();
        o.addProperty("id", id);
        if (subjectId != null && !subjectId.isBlank()) {
            o.addProperty("subject_id", subjectId);
        }
        // strategy_id siempre presente como null (sesión libre).
        o.add("strategy_id", strategyId == null ? JsonNull.INSTANCE : new JsonPrimitive(strategyId));
        o.addProperty("topic", topic == null ? "" : topic);
        o.addProperty("planned_min", plannedMin);
        o.addProperty("actual_sec", actualSec);
        o.addProperty("started_at", startedAt);
        o.addProperty("ended_at", endedAt == null ? "" : endedAt);
        o.addProperty("status", status);
        if (eventId != null && !eventId.isBlank()) {
            o.addProperty("event_id", eventId);
        }
        o.addProperty("updated_at", updatedAt);
        return o;
    }
}
