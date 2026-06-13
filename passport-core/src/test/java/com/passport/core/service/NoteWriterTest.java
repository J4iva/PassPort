package com.passport.core.service;

import com.passport.core.model.NoteIntent;
import com.passport.core.model.NoteMode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NoteWriterTest {

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");
    // 2026-06-13 17:30 hora local de Madrid, congelada para tests deterministas.
    private static final Clock FIXED = Clock.fixed(
            LocalDateTime.of(2026, 6, 13, 17, 30).atZone(MADRID).toInstant(), MADRID);

    private NoteIntent note(String topic, String subject, String body) {
        return new NoteIntent(topic, subject, body, NoteMode.DICTATED, null, 0.9);
    }

    @Test
    void writesNoteWithExpectedNameAndContent(@TempDir Path repo) throws Exception {
        FakeGitGateway git = new FakeGitGateway(repo);
        NoteResult r = new NoteWriter(git, FIXED).createNote(note("Integrales por partes", "Cálculo", "Apunte."));

        assertEquals(1, git.updates);
        assertEquals(1, git.commits.size());
        assertEquals("notes/2026-06-13 1730 - Cálculo - Integrales por partes.md", r.relativePath());

        Path file = repo.resolve("notes").resolve("2026-06-13 1730 - Cálculo - Integrales por partes.md");
        assertTrue(Files.exists(file));
        String md = Files.readString(file);
        assertTrue(md.startsWith("---\ncreated: 2026-06-13T17:30:00\napp: pass\nsubject: Cálculo\n"), md);
        assertTrue(md.contains("## Apuntes\n\nApunte.\n\n## Dudas"), md);

        // Las notas NO crean data/subjects; el manifest sí se asegura.
        assertFalse(Files.exists(repo.resolve("data").resolve("subjects")));
        assertTrue(Files.exists(repo.resolve("manifest.json")));
    }

    @Test
    void addsSuffixOnCollision(@TempDir Path repo) throws Exception {
        NoteWriter writer = new NoteWriter(new FakeGitGateway(repo), FIXED);
        NoteResult first = writer.createNote(note("Tema", "Cálculo", "uno"));
        NoteResult second = writer.createNote(note("Tema", "Cálculo", "dos"));

        assertEquals("notes/2026-06-13 1730 - Cálculo - Tema.md", first.relativePath());
        assertEquals("notes/2026-06-13 1730 - Cálculo - Tema (2).md", second.relativePath());
        assertEquals(2, countMd(repo.resolve("notes")));
    }

    private static int countMd(Path dir) throws Exception {
        try (Stream<Path> s = Files.list(dir)) {
            return (int) s.filter(p -> p.toString().endsWith(".md")).count();
        }
    }
}
