package com.passport.bot;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Carga sencilla de un fichero {@code .env} para comodidad en desarrollo. NO es un
 * almacén de secretos: el fichero está en {@code .gitignore} y solo evita exportar
 * variables a mano en cada sesión.
 *
 * <p>Precedencia: una variable de entorno REAL siempre gana sobre el {@code .env}
 * (puedes sobreescribir sin editar el fichero). Si no hay {@code .env}, no pasa nada.
 */
public final class DotEnv {

    private final Map<String, String> values;

    private DotEnv(Map<String, String> values) {
        this.values = values;
    }

    /** Busca un {@code .env} en el directorio actual y hasta 3 niveles por encima. */
    public static DotEnv load() {
        Path dir = Path.of("").toAbsolutePath();
        for (int i = 0; i < 4 && dir != null; i++) {
            Path candidate = dir.resolve(".env");
            if (Files.isRegularFile(candidate)) {
                return new DotEnv(parse(candidate));
            }
            dir = dir.getParent();
        }
        return new DotEnv(Map.of());
    }

    /** Devuelve la variable de entorno si existe; si no, la del {@code .env}; si no, {@code null}. */
    public String get(String key) {
        String env = System.getenv(key);
        if (env != null && !env.isBlank()) {
            return env;
        }
        return values.get(key);
    }

    private static Map<String, String> parse(Path file) {
        Map<String, String> map = new HashMap<>();
        try {
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            for (String raw : lines) {
                String line = raw.strip();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                int eq = line.indexOf('=');
                if (eq <= 0) {
                    continue;
                }
                String key = line.substring(0, eq).strip();
                String value = stripQuotes(line.substring(eq + 1).strip());
                map.put(key, value);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo leer " + file, e);
        }
        return map;
    }

    private static String stripQuotes(String v) {
        if (v.length() >= 2
                && ((v.startsWith("\"") && v.endsWith("\"")) || (v.startsWith("'") && v.endsWith("'")))) {
            return v.substring(1, v.length() - 1);
        }
        return v;
    }
}
