package com.passport.core.repo;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.passport.core.model.SubjectRecord;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Resuelve el {@code subject_id} a partir del nombre que dijo el usuario leyendo
 * {@code data/subjects/} del repo recién traído (§4 del doc). Reutilizar el id
 * existente evita el "baile de fusión" de PASS.
 */
public final class SubjectResolver {

    /** Resultado de resolver una asignatura: su id y si hubo que crearla. */
    public record Resolved(String id, boolean created) {
    }

    /**
     * Resuelve el {@code subject_id} por nombre y, si no existe, crea la asignatura en el
     * mismo push (§4). Patrón compartido por las escrituras de tarea/evento/sesión.
     */
    public Resolved resolveOrCreate(Path workTree, String name, RepoWriter repo) throws IOException {
        String trimmed = name.trim();
        Optional<SubjectRecord> existing = findByName(workTree, trimmed);
        if (existing.isPresent()) {
            return new Resolved(existing.get().id(), false);
        }
        SubjectRecord created = SubjectRecord.create(trimmed);
        repo.writeSubject(workTree, created);
        return new Resolved(created.id(), true);
    }

    /** Busca una asignatura por nombre (sin distinguir mayúsculas/espacios extra). */
    public Optional<SubjectRecord> findByName(Path workTree, String name) {
        if (name == null || name.isBlank()) {
            return Optional.empty();
        }
        Path dir = workTree.resolve("data").resolve("subjects");
        if (!Files.isDirectory(dir)) {
            return Optional.empty();
        }
        String target = name.trim().toLowerCase(Locale.ROOT);
        try (Stream<Path> files = Files.list(dir)) {
            return files
                    .filter(p -> p.getFileName().toString().endsWith(".json"))
                    .map(SubjectResolver::parseQuietly)
                    .filter(s -> s != null && s.name() != null
                            && s.name().trim().toLowerCase(Locale.ROOT).equals(target))
                    .findFirst();
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo leer data/subjects/", e);
        }
    }

    private static SubjectRecord parseQuietly(Path file) {
        try {
            String raw = Files.readString(file, StandardCharsets.UTF_8);
            JsonObject o = JsonParser.parseString(raw).getAsJsonObject();
            return new SubjectRecord(
                    getString(o, "id"),
                    getString(o, "name"),
                    getString(o, "color"),
                    o.has("archived") && o.get("archived").getAsBoolean(),
                    getString(o, "updated_at"));
        } catch (Exception e) {
            // Fichero ajeno o corrupto: lo ignoramos en silencio, como hace PASS.
            return null;
        }
    }

    private static String getString(JsonObject o, String key) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : "";
    }
}
