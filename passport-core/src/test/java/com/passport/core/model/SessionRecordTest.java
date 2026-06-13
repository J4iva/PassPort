package com.passport.core.model;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SessionRecordTest {

    private static final String SESSION = "11111111-1111-4111-8111-111111111111";
    private static final String SUBJECT = "22222222-2222-4222-8222-222222222222";
    private static final String EVENT = "33333333-3333-4333-8333-333333333333";

    @Test
    void plannedSessionMatchesPassFormat() {
        SessionRecord s = SessionRecord.planned(
                SESSION, SUBJECT, "Integrales por partes", 50,
                "2026-06-14T14:00:00Z", EVENT, "2026-06-13T17:30:00Z");
        JsonObject o = s.toJson();

        assertEquals(SESSION, o.get("id").getAsString());
        assertEquals(SUBJECT, o.get("subject_id").getAsString());
        assertTrue(o.get("strategy_id").isJsonNull(), "strategy_id debe ser null");
        assertEquals("Integrales por partes", o.get("topic").getAsString());
        assertEquals(50, o.get("planned_min").getAsInt());
        assertEquals(0, o.get("actual_sec").getAsInt());
        assertEquals("2026-06-14T14:00:00Z", o.get("started_at").getAsString());
        assertEquals("", o.get("ended_at").getAsString());
        assertEquals("planned", o.get("status").getAsString());
        assertEquals(EVENT, o.get("event_id").getAsString());
        assertEquals("2026-06-13T17:30:00Z", o.get("updated_at").getAsString());

        // PassPort NUNCA escribe los campos de reanudación interna de PASS.
        assertFalse(o.has("resume_phase_index"));
        assertFalse(o.has("resume_phase_elapsed_sec"));
    }

    @Test
    void freeSessionOmitsSubjectId() {
        SessionRecord s = SessionRecord.planned(
                SESSION, null, null, 25, "2026-06-14T14:00:00Z", EVENT, "2026-06-13T17:30:00Z");
        JsonObject o = s.toJson();
        assertFalse(o.has("subject_id"));
        assertEquals("", o.get("topic").getAsString());
        assertTrue(o.get("strategy_id").isJsonNull());
    }
}
