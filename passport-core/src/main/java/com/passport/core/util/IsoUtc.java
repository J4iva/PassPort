package com.passport.core.util;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.regex.Pattern;

/**
 * Fechas en el formato EXACTO que PASS emite/espera: ISO-8601 en UTC con sufijo
 * {@code Z} y segundos, p. ej. {@code 2026-06-13T17:30:00Z} (§3 del doc).
 *
 * <p>Toda hora local del usuario se convierte a UTC ANTES de escribir.
 */
public final class IsoUtc {

    private static final DateTimeFormatter FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'");

    private static final Pattern PATTERN =
            Pattern.compile("^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}Z$");

    private IsoUtc() {
    }

    /** Formatea un instante como UTC con segundos y {@code Z}. */
    public static String format(Instant instant) {
        return FORMAT.format(instant.atZone(ZoneOffset.UTC));
    }

    /** Instante actual (reloj del sistema) en formato UTC. Reloj LWW = "ahora". */
    public static String now() {
        return now(Clock.systemUTC());
    }

    /** Variante testeable con reloj inyectado. */
    public static String now(Clock clock) {
        return format(Instant.now(clock));
    }

    /** Convierte una hora LOCAL del usuario en su zona a string UTC. */
    public static String fromLocal(LocalDateTime local, ZoneId zone) {
        return format(local.atZone(zone).toInstant());
    }

    /** {@code true} si {@code s} cumple el formato UTC canónico de PASS. */
    public static boolean isValid(String s) {
        return s != null && PATTERN.matcher(s).matches();
    }
}
