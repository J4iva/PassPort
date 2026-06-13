package com.passport.core.util;

import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Generación y validación de UUID en el formato EXACTO que PASS espera: minúscula,
 * sin llaves, 8-4-4-4-12. El nombre del fichero {@code <uuid>.json} debe coincidir
 * con este valor o PASS ignora el fichero en silencio (§3 del doc).
 *
 * <p>Seguridad: el UUID lo genera SIEMPRE el código, nunca el LLM (§8.2).
 */
public final class Uuids {

    private static final Pattern PATTERN = Pattern.compile(
            "^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$");

    private Uuids() {
    }

    /** Genera un UUID v4 nuevo en minúscula y sin llaves. */
    public static String newId() {
        return UUID.randomUUID().toString().toLowerCase(Locale.ROOT);
    }

    /** {@code true} si {@code s} tiene el formato UUID canónico que PASS acepta. */
    public static boolean isValid(String s) {
        return s != null && PATTERN.matcher(s).matches();
    }
}
