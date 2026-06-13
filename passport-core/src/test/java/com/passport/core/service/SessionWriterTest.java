package com.passport.core.service;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.passport.core.model.SessionIntent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SessionWriterTest {

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");
    private static final Clock FIXED = Clock.fixed(
            LocalDateTime.of(2026, 6, 13, 17, 30).atZone(MADRID).toInstant(), MADRID);

    @Test
    void createsLinkedSessionAndEventWithCrossReferences(@TempDir Path repo) throws Exception {
        FakeGitGateway git = new FakeGitGateway(repo);
        // 14/06/2026 17:00 Madrid (verano) → 15:00Z; default 50 min → fin 15:50Z
        SessionIntent intent = new SessionIntent("Historia", "Repaso", LocalDateTime.of(2026, 6, 14, 17, 0), 0, 0.9);
        SessionResult r = new SessionWriter(git, MADRID, FIXED).createSession(intent);

        // Un solo push con los dos ficheros.
        assertEquals(1, git.commits.size());

        JsonObject session = readJson(onlyJsonIn(repo.resolve("data").resolve("sessions")));
        JsonObject event = readJson(onlyJsonIn(repo.resolve("data").resolve("events")));

        // Referencias cruzadas correctas.
        assertEquals(session.get("id").getAsString(), event.get("source_session_id").getAsString());
        assertEquals(event.get("id").getAsString(), session.get("event_id").getAsString());
        assertEquals(r.sessionId(), session.get("id").getAsString());
        assertEquals(r.eventId(), event.get("id").getAsString());

        // Sesión planificada con valores esperados.
        assertEquals("planned", session.get("status").getAsString());
        assertEquals(50, session.get("planned_min").getAsInt());
        assertTrue(session.get("strategy_id").isJsonNull());
        assertEquals("2026-06-14T15:00:00Z", session.get("started_at").getAsString());

        // Evento de planificación.
        assertEquals("Sesión: Historia", event.get("title").getAsString());
        assertEquals("2026-06-14T15:00:00Z", event.get("start_utc").getAsString());
        assertEquals("2026-06-14T15:50:00Z", event.get("end_utc").getAsString());
        assertFalse(event.get("title").getAsString().startsWith("[T]"));
    }

    @Test
    void freeSessionUsesGenericTitleAndNoSubject(@TempDir Path repo) throws Exception {
        FakeGitGateway git = new FakeGitGateway(repo);
        SessionIntent intent = new SessionIntent(null, null, LocalDateTime.of(2026, 6, 14, 17, 0), 25, 0.9);
        new SessionWriter(git, MADRID, FIXED).createSession(intent);

        JsonObject event = readJson(onlyJsonIn(repo.resolve("data").resolve("events")));
        JsonObject session = readJson(onlyJsonIn(repo.resolve("data").resolve("sessions")));
        assertEquals("Sesión de estudio", event.get("title").getAsString());
        assertEquals(25, session.get("planned_min").getAsInt());
        assertFalse(session.has("subject_id"));
        assertFalse(Files.exists(repo.resolve("data").resolve("subjects")));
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
