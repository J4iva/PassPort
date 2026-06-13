package com.passport.core.repo;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Guard de versión {@code manifest.json}. PASS soporta hoy {@code format: 1}.
 * Reglas (§3 del doc): si falta, escribimos {@code {"format":1}}; si existe, NUNCA
 * subimos el número por encima de lo que PASS soporta.
 */
public final class Manifest {

    /** Versión de formato que PassPort escribe (igual a la que soporta PASS hoy). */
    public static final int FORMAT = 1;

    private static final com.google.gson.Gson GSON =
            new GsonBuilder().setPrettyPrinting().create();

    private Manifest() {
    }

    /** Crea {@code manifest.json} con {@code format:1} si no existe. No lo degrada ni sube. */
    public static void ensure(Path workTree) throws IOException {
        Path file = workTree.resolve("manifest.json");
        if (Files.exists(file)) {
            return;
        }
        JsonObject o = new JsonObject();
        o.addProperty("format", FORMAT);
        Files.writeString(file, GSON.toJson(o) + System.lineSeparator(), StandardCharsets.UTF_8);
    }
}
