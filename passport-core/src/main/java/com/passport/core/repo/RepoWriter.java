package com.passport.core.repo;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.passport.core.model.EventRecord;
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

    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();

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
