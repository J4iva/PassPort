package com.passport.core.model;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EventRecordTest {

    private static final String DUE = "2026-06-20T20:00:00Z";
    private static final String NOW = "2026-06-13T17:30:00Z";
    private static final String SUBJECT = "a1b2c3d4-1111-4222-8333-444455556666";

    @Test
    void taskAddsPrefixAndSetsStartEqualsEnd() {
        EventRecord t = EventRecord.task("Entregar práctica 3", SUBJECT, DUE, NOW);
        assertEquals("[T] Entregar práctica 3", t.title());
        assertEquals(DUE, t.startUtc());
        assertEquals(DUE, t.endUtc());
        assertFalse(t.allDay());
        assertTrue(com.passport.core.util.Uuids.isValid(t.id()));
    }

    @Test
    void taskPrefixIsNotDuplicated() {
        EventRecord t = EventRecord.task("[T] Ya tiene prefijo", SUBJECT, DUE, NOW);
        assertEquals("[T] Ya tiene prefijo", t.title());
    }

    @Test
    void jsonHasExactKeysAndOmitsNullOptionals() {
        JsonObject o = EventRecord.task("X", SUBJECT, DUE, NOW).toJson();
        assertTrue(o.has("id"));
        assertTrue(o.has("title"));
        assertTrue(o.has("start_utc"));
        assertTrue(o.has("end_utc"));
        assertTrue(o.has("all_day"));
        assertTrue(o.has("rrule"));
        assertTrue(o.has("subject_id"));
        assertTrue(o.has("updated_at"));
        // source_session_id es null → se omite
        assertFalse(o.has("source_session_id"));
        // Nunca se filtran campos de Google
        assertFalse(o.has("provider"));
        assertFalse(o.has("external_id"));
        assertEquals(SUBJECT, o.get("subject_id").getAsString());
    }
}
