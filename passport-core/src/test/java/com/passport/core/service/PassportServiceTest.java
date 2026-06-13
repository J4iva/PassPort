package com.passport.core.service;

import com.passport.core.model.EventIntent;
import com.passport.core.model.NoteIntent;
import com.passport.core.model.NoteMode;
import com.passport.core.model.SessionIntent;
import com.passport.core.model.TaskIntent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PassportServiceTest {

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");

    @Test
    void routesTaskIntentToEvent(@TempDir Path repo) throws Exception {
        PassportService svc = new PassportService(new FakeGitGateway(repo), MADRID);
        Outcome o = svc.apply(new TaskIntent("Entregar X", "Cálculo",
                LocalDateTime.of(2026, 6, 20, 22, 0), 0.9));

        assertInstanceOf(TaskResult.class, o);
        assertTrue(hasFile(repo.resolve("data").resolve("events"), ".json"));
    }

    @Test
    void routesNoteIntentToNoteFileWithoutSubjects(@TempDir Path repo) throws Exception {
        PassportService svc = new PassportService(new FakeGitGateway(repo), MADRID);
        Outcome o = svc.apply(new NoteIntent("Tema", "Cálculo", "apunte", NoteMode.DICTATED, null, 0.9));

        assertInstanceOf(NoteResult.class, o);
        assertTrue(hasFile(repo.resolve("notes"), ".md"));
        assertFalse(Files.exists(repo.resolve("data").resolve("subjects")));
    }

    @Test
    void routesEventIntentToEvent(@TempDir Path repo) throws Exception {
        PassportService svc = new PassportService(new FakeGitGateway(repo), MADRID);
        Outcome o = svc.apply(new EventIntent("Clase", "Cálculo",
                LocalDateTime.of(2026, 6, 15, 10, 0), null, false, 0.9));

        assertInstanceOf(EventResult.class, o);
        assertTrue(hasFile(repo.resolve("data").resolve("events"), ".json"));
    }

    @Test
    void routesSessionIntentToLinkedSessionAndEvent(@TempDir Path repo) throws Exception {
        PassportService svc = new PassportService(new FakeGitGateway(repo), MADRID);
        Outcome o = svc.apply(new SessionIntent("Historia", "Repaso",
                LocalDateTime.of(2026, 6, 15, 17, 0), 0, 0.9));

        assertInstanceOf(SessionResult.class, o);
        assertTrue(hasFile(repo.resolve("data").resolve("sessions"), ".json"));
        assertTrue(hasFile(repo.resolve("data").resolve("events"), ".json"));
    }

    private static boolean hasFile(Path dir, String ext) throws Exception {
        if (!Files.isDirectory(dir)) {
            return false;
        }
        try (Stream<Path> s = Files.list(dir)) {
            return s.anyMatch(p -> p.toString().endsWith(ext));
        }
    }
}
