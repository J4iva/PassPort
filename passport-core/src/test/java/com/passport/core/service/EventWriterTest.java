package com.passport.core.service;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.passport.core.model.EventIntent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EventWriterTest {

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");

    @Test
    void createsTimedEventWithoutTaskPrefixAndDefaultOneHour(@TempDir Path repo) throws Exception {
        FakeGitGateway git = new FakeGitGateway(repo);
        // 15/06/2026 10:00 Madrid (verano, UTC+2) → 08:00Z; fin por defecto +1h → 09:00Z
        EventIntent intent = new EventIntent("Clase de Cálculo", "Cálculo",
                LocalDateTime.of(2026, 6, 15, 10, 0), null, false, 0.9);
        EventResult r = new EventWriter(git, MADRID).createEvent(intent);

        assertEquals(1, git.commits.size());
        assertTrue(r.subjectCreated());

        JsonObject e = readJson(onlyJsonIn(repo.resolve("data").resolve("events")));
        assertEquals("Clase de Cálculo", e.get("title").getAsString());
        assertFalse(e.get("title").getAsString().startsWith("[T]"), "un evento no lleva [T]");
        assertEquals("2026-06-15T08:00:00Z", e.get("start_utc").getAsString());
        assertEquals("2026-06-15T09:00:00Z", e.get("end_utc").getAsString());
        assertFalse(e.get("all_day").getAsBoolean());
        assertTrue(e.has("subject_id"));
    }

    @Test
    void createsAllDayEventWhenNoTime(@TempDir Path repo) throws Exception {
        FakeGitGateway git = new FakeGitGateway(repo);
        // Día completo el 06/12/2026 (Madrid invierno, UTC+1): 00:00 → 05/12 23:00Z
        EventIntent intent = new EventIntent("Festivo", null,
                LocalDateTime.of(2026, 12, 6, 0, 0), null, true, 0.9);
        new EventWriter(git, MADRID).createEvent(intent);

        JsonObject e = readJson(onlyJsonIn(repo.resolve("data").resolve("events")));
        assertTrue(e.get("all_day").getAsBoolean());
        assertEquals("2026-12-05T23:00:00Z", e.get("start_utc").getAsString());
        assertEquals("2026-12-06T22:59:00Z", e.get("end_utc").getAsString());
        assertFalse(e.has("subject_id"), "sin asignatura → sin subject_id");
    }

    private static JsonObject readJson(Path p) throws IOException {
        return JsonParser.parseString(Files.readString(p)).getAsJsonObject();
    }

    private static Path onlyJsonIn(Path dir) throws IOException {
        try (Stream<Path> s = Files.list(dir)) {
            List<Path> all = s.filter(p -> p.toString().endsWith(".json")).toList();
            assertEquals(1, all.size(), "se esperaba 1 fichero en " + dir);
            return all.get(0);
        }
    }
}
