package com.passport.core.service;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.passport.core.model.Intent;
import com.passport.core.model.IntentType;
import com.passport.core.util.ValidationException;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TaskWriterTest {

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");

    private Intent taskIntent(String title, String subject) {
        return new Intent(IntentType.TASK, title, subject,
                LocalDateTime.of(2026, 6, 20, 22, 0), 0.95);
    }

    @Test
    void createsManifestSubjectAndTaskWithExpectedFormat(@TempDir Path repo) throws Exception {
        FakeGitGateway git = new FakeGitGateway(repo);
        TaskResult r = new TaskWriter(git, MADRID).createTask(taskIntent("Entregar práctica 3", "Cálculo"));

        // Trajo el repo antes de escribir y publicó una vez.
        assertEquals(1, git.updates);
        assertEquals(1, git.commits.size());
        assertTrue(r.subjectCreated());

        // manifest.json {format:1}
        JsonObject manifest = readJson(repo.resolve("manifest.json"));
        assertEquals(1, manifest.get("format").getAsInt());

        // El evento se llama <id>.json y su id coincide.
        Path eventFile = onlyJsonIn(repo.resolve("data").resolve("events"));
        JsonObject ev = readJson(eventFile);
        assertEquals(ev.get("id").getAsString() + ".json", eventFile.getFileName().toString());
        assertEquals("[T] Entregar práctica 3", ev.get("title").getAsString());
        assertEquals("2026-06-20T20:00:00Z", ev.get("start_utc").getAsString());
        assertEquals(ev.get("start_utc").getAsString(), ev.get("end_utc").getAsString());

        // La asignatura existe y el subject_id del evento apunta a ella.
        Path subjectFile = onlyJsonIn(repo.resolve("data").resolve("subjects"));
        JsonObject subj = readJson(subjectFile);
        assertEquals("Cálculo", subj.get("name").getAsString());
        assertEquals(subj.get("id").getAsString(), ev.get("subject_id").getAsString());
    }

    @Test
    void reusesExistingSubjectOnSecondTask(@TempDir Path repo) throws Exception {
        FakeGitGateway git = new FakeGitGateway(repo);
        TaskWriter writer = new TaskWriter(git, MADRID);
        TaskResult first = writer.createTask(taskIntent("Tarea 1", "Historia"));
        TaskResult second = writer.createTask(taskIntent("Tarea 2", "historia")); // distinta caja

        assertTrue(first.subjectCreated());
        assertEquals(false, second.subjectCreated());
        // Solo una asignatura escrita pese a dos tareas.
        assertEquals(1, countJsonIn(repo.resolve("data").resolve("subjects")));
        assertEquals(2, countJsonIn(repo.resolve("data").resolve("events")));
    }

    @Test
    void rejectsTaskWithoutSubject(@TempDir Path repo) {
        TaskWriter writer = new TaskWriter(new FakeGitGateway(repo), MADRID);
        assertThrows(ValidationException.class,
                () -> writer.createTask(taskIntent("Sin asignatura", null)));
    }

    @Test
    void rejectsNonTaskIntent(@TempDir Path repo) {
        TaskWriter writer = new TaskWriter(new FakeGitGateway(repo), MADRID);
        Intent note = new Intent(IntentType.NOTE, "x", "Cálculo",
                LocalDateTime.of(2026, 6, 20, 22, 0), 0.9);
        assertThrows(ValidationException.class, () -> writer.createTask(note));
    }

    private static JsonObject readJson(Path p) throws IOException {
        return JsonParser.parseString(Files.readString(p)).getAsJsonObject();
    }

    private static Path onlyJsonIn(Path dir) throws IOException {
        List<Path> all = listJson(dir);
        assertEquals(1, all.size(), "se esperaba 1 fichero en " + dir);
        return all.get(0);
    }

    private static int countJsonIn(Path dir) throws IOException {
        return listJson(dir).size();
    }

    private static List<Path> listJson(Path dir) throws IOException {
        try (Stream<Path> s = Files.list(dir)) {
            return s.filter(p -> p.toString().endsWith(".json")).toList();
        }
    }
}
