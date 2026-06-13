package com.passport.core.util;

import com.passport.core.model.EventRecord;
import com.passport.core.model.SessionRecord;
import com.passport.core.model.SubjectRecord;

import java.nio.charset.StandardCharsets;
import java.util.Set;

/**
 * Última línea de defensa antes de escribir en el repo (§8.4 del doc). PASS revalida
 * e ignora lo malformado, pero PassPort NO debe depender solo de eso. Si algo no
 * cumple, lanzamos {@link ValidationException} y NO se escribe nada.
 */
public final class Validation {

    /** PASS ignora ficheros mayores de 256 KiB. */
    public static final int MAX_FILE_BYTES = 256 * 1024;

    /** Estados válidos de una sesión (§5.4). */
    private static final Set<String> SESSION_STATUSES = Set.of("planned", "completed", "aborted");

    private Validation() {
    }

    /** Valida una asignatura. */
    public static void checkSubject(SubjectRecord s) {
        requireUuid(s.id(), "subject.id");
        requireNonBlank(s.name(), "subject.name");
        requireIso(s.updatedAt(), "subject.updated_at");
        checkContentSize(s.toJson().toString(), "subject " + s.id());
    }

    /** Valida un evento/tarea. */
    public static void checkEvent(EventRecord e) {
        requireUuid(e.id(), "event.id");
        if (e.title() == null) {
            throw new ValidationException("event.title no puede ser null");
        }
        requireIso(e.startUtc(), "event.start_utc");
        requireIso(e.endUtc(), "event.end_utc");
        requireIso(e.updatedAt(), "event.updated_at");
        if (e.subjectId() != null && !e.subjectId().isBlank()) {
            requireUuid(e.subjectId(), "event.subject_id");
        }
        checkContentSize(e.toJson().toString(), "event " + e.id());
    }

    /** Valida una sesión de estudio (§5.4). */
    public static void checkSession(SessionRecord s) {
        requireUuid(s.id(), "session.id");
        if (!SESSION_STATUSES.contains(s.status())) {
            throw new ValidationException("session.status inválido: " + s.status());
        }
        requireIso(s.startedAt(), "session.started_at");
        requireIso(s.updatedAt(), "session.updated_at");
        if (s.subjectId() != null && !s.subjectId().isBlank()) {
            requireUuid(s.subjectId(), "session.subject_id");
        }
        if (s.strategyId() != null && !s.strategyId().isBlank()) {
            requireUuid(s.strategyId(), "session.strategy_id");
        }
        if (s.eventId() != null && !s.eventId().isBlank()) {
            requireUuid(s.eventId(), "session.event_id");
        }
        checkContentSize(s.toJson().toString(), "session " + s.id());
    }

    /** Comprueba que un UUID destinado a ser nombre de fichero es válido. */
    public static void requireUuid(String value, String field) {
        if (!Uuids.isValid(value)) {
            throw new ValidationException(field + " no es un UUID válido: " + value);
        }
    }

    private static void requireIso(String value, String field) {
        if (!IsoUtc.isValid(value)) {
            throw new ValidationException(field + " no es ISO-8601 UTC (yyyy-MM-ddTHH:mm:ssZ): " + value);
        }
    }

    private static void requireNonBlank(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new ValidationException(field + " no puede estar vacío");
        }
    }

    /** Comprueba que un contenido (JSON o Markdown) no supera 256 KiB. */
    public static void checkContentSize(String content, String what) {
        int bytes = content.getBytes(StandardCharsets.UTF_8).length;
        if (bytes > MAX_FILE_BYTES) {
            throw new ValidationException(what + " supera 256 KiB (" + bytes + " bytes); PASS lo ignoraría");
        }
    }
}
