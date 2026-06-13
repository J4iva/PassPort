package com.passport.core.repo;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.passport.core.model.EventRecord;
import com.passport.core.model.NoteRecord;
import com.passport.core.model.SessionRecord;
import com.passport.core.model.SubjectRecord;
import com.passport.core.util.Validation;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Único punto de escritura de ficheros de datos en el repo. SIEMPRE valida con
 * {@link Validation} antes de tocar el disco y deriva el nombre del fichero del
 * {@code id} del registro (nunca de texto del usuario ni del LLM), garantizando
 * la regla "nombre de fichero = id" de PASS (§3 del doc).
 */
public final class RepoWriter {

    // serializeNulls: preserva los null explícitos (p. ej. session.strategy_id, §5.4).
    private final Gson gson = new GsonBuilder().setPrettyPrinting().serializeNulls().create();

    /** Asegura {@code manifest.json {format:1}}. */
    public void ensureManifest(Path workTree) throws IOException {
        Manifest.ensure(workTree);
    }

    /** Valida y escribe {@code data/subjects/<id>.json}. */
    public Path writeSubject(Path workTree, SubjectRecord subject) throws IOException {
        Validation.checkSubject(subject);
        return write(workTree.resolve("data").resolve("subjects"), subject.id(), subject.toJson().toString());
    }

    /** Valida y escribe {@code data/events/<id>.json}. */
    public Path writeEvent(Path workTree, EventRecord event) throws IOException {
        Validation.checkEvent(event);
        return write(workTree.resolve("data").resolve("events"), event.id(), event.toJson().toString());
    }

    /** Valida y escribe {@code data/sessions/<id>.json}. */
    public Path writeSession(Path workTree, SessionRecord session) throws IOException {
        Validation.checkSession(session);
        return write(workTree.resolve("data").resolve("sessions"), session.id(), session.toJson().toString());
    }

    /**
     * Valida y escribe {@code notes/<stem>.md}. El nombre lo deriva el código del propio
     * registro (fecha + asignatura/tema saneados), nunca de texto crudo del LLM. Si el
     * nombre ya existe, añade un sufijo ` (2)`, ` (3)`… (§6.1), de modo que el espejo
     * aditivo de notas de PASS nunca pisa una nota previa.
     */
    public Path writeNote(Path workTree, NoteRecord note) throws IOException {
        String markdown = note.toMarkdown();
        Validation.checkContentSize(markdown, "nota \"" + note.topic() + "\"");
        Path dir = workTree.resolve("notes");
        Files.createDirectories(dir);
        Path file = uniqueFile(dir, note.fileStem());
        // Defensa en profundidad: el stem está saneado (sin separadores), pero re-confirmamos.
        if (!file.normalize().startsWith(dir.normalize())) {
            throw new IllegalStateException("Ruta de nota fuera de destino: " + file);
        }
        Files.writeString(file, markdown, StandardCharsets.UTF_8);
        return file;
    }

    /** Primer nombre libre: {@code <stem>.md}, {@code <stem> (2).md}, {@code <stem> (3).md}… */
    private static Path uniqueFile(Path dir, String stem) {
        Path candidate = dir.resolve(stem + ".md");
        int n = 2;
        while (Files.exists(candidate)) {
            candidate = dir.resolve(stem + " (" + n + ").md");
            n++;
        }
        return candidate;
    }

    private Path write(Path dir, String id, String json) throws IOException {
        // Defensa en profundidad: el id ya está validado, pero re-confirmamos que el
        // nombre de fichero no escapa del directorio destino.
        Validation.requireUuid(id, "id (nombre de fichero)");
        Files.createDirectories(dir);
        Path file = dir.resolve(id + ".json");
        if (!file.normalize().startsWith(dir.normalize())) {
            throw new IllegalStateException("Ruta de fichero fuera de destino: " + file);
        }
        // Re-formateo bonito para diffs limpios (cualquier JSON válido vale para PASS).
        String pretty = gson.toJson(com.google.gson.JsonParser.parseString(json));
        Files.writeString(file, pretty + System.lineSeparator(), StandardCharsets.UTF_8);
        return file;
    }
}
