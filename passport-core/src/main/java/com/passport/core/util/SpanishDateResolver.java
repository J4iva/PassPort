package com.passport.core.util;

import java.text.Normalizer;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Resuelve de forma DETERMINISTA expresiones de fecha en español a partir del texto del
 * usuario, sin depender del LLM (que con modelos pequeños se equivoca en la aritmética de
 * fechas). Es la parte fiable: el frontend le da prioridad sobre la fecha del LLM y, si esto
 * no detecta nada, cae a la del LLM y, en último término, a la confirmación humana.
 *
 * <p>Puro y testeable; portable a la futura app Android.
 */
public final class SpanishDateResolver {

    /** Fecha resuelta: instante y si el texto traía hora (si no, es de día completo). */
    public record ResolvedDate(LocalDateTime dateTime, boolean hasTime) {
    }

    private static final Map<String, DayOfWeek> WEEKDAYS = Map.of(
            "lunes", DayOfWeek.MONDAY,
            "martes", DayOfWeek.TUESDAY,
            "miercoles", DayOfWeek.WEDNESDAY,
            "jueves", DayOfWeek.THURSDAY,
            "viernes", DayOfWeek.FRIDAY,
            "sabado", DayOfWeek.SATURDAY,
            "domingo", DayOfWeek.SUNDAY);

    private static final Map<String, Integer> MONTHS = Map.ofEntries(
            Map.entry("enero", 1), Map.entry("febrero", 2), Map.entry("marzo", 3),
            Map.entry("abril", 4), Map.entry("mayo", 5), Map.entry("junio", 6),
            Map.entry("julio", 7), Map.entry("agosto", 8), Map.entry("septiembre", 9),
            Map.entry("setiembre", 9), Map.entry("octubre", 10), Map.entry("noviembre", 11),
            Map.entry("diciembre", 12));

    private static final Map<String, Integer> NUMBER_WORDS = Map.ofEntries(
            Map.entry("un", 1), Map.entry("uno", 1), Map.entry("una", 1), Map.entry("dos", 2),
            Map.entry("tres", 3), Map.entry("cuatro", 4), Map.entry("cinco", 5),
            Map.entry("seis", 6), Map.entry("siete", 7), Map.entry("ocho", 8),
            Map.entry("nueve", 9), Map.entry("diez", 10));

    private SpanishDateResolver() {
    }

    /** Intenta resolver una fecha (y hora si la hay) a partir del texto, relativa a {@code today}. */
    public static Optional<ResolvedDate> resolve(String text, LocalDate today) {
        if (text == null || text.isBlank()) {
            return Optional.empty();
        }
        String n = normalize(text);
        Optional<LocalDate> date = findDate(n, today);
        if (date.isEmpty()) {
            return Optional.empty();
        }
        Optional<LocalTime> time = findTime(n);
        LocalDateTime dt = date.get().atTime(time.orElse(LocalTime.MIDNIGHT));
        return Optional.of(new ResolvedDate(dt, time.isPresent()));
    }

    private static Optional<LocalDate> findDate(String n, LocalDate today) {
        Optional<LocalDate> d = numericDate(n, today);
        if (d.isPresent()) {
            return d;
        }
        d = dayOfMonth(n, today);
        if (d.isPresent()) {
            return d;
        }
        d = weekday(n, today);
        if (d.isPresent()) {
            return d;
        }
        return relative(n, today);
    }

    // 20/06, 20-06, 20/06/2026
    private static Optional<LocalDate> numericDate(String n, LocalDate today) {
        Matcher m = Pattern.compile("(?<![\\d/])(\\d{1,2})[/-](\\d{1,2})(?:[/-](\\d{2,4}))?").matcher(n);
        if (!m.find()) {
            return Optional.empty();
        }
        int day = Integer.parseInt(m.group(1));
        int month = Integer.parseInt(m.group(2));
        if (day < 1 || day > 31 || month < 1 || month > 12) {
            return Optional.empty();
        }
        if (m.group(3) != null) {
            int y = Integer.parseInt(m.group(3));
            return safeDate(y < 100 ? 2000 + y : y, month, day);
        }
        return rollForward(today, month, day);
    }

    // "el 20 de junio"
    private static Optional<LocalDate> dayOfMonth(String n, LocalDate today) {
        Matcher m = Pattern.compile("(\\d{1,2})\\s+de\\s+([a-z]+)").matcher(n);
        while (m.find()) {
            Integer month = MONTHS.get(m.group(2));
            if (month != null) {
                int day = Integer.parseInt(m.group(1));
                if (day >= 1 && day <= 31) {
                    return rollForward(today, month, day);
                }
            }
        }
        return Optional.empty();
    }

    // "el viernes", "viernes que viene", "proximo lunes"
    private static Optional<LocalDate> weekday(String n, LocalDate today) {
        for (Map.Entry<String, DayOfWeek> e : WEEKDAYS.entrySet()) {
            int idx = indexOfWord(n, e.getKey());
            if (idx < 0) {
                continue;
            }
            LocalDate nearest = nearestFutureWeekday(today, e.getValue());
            if (mentionsNextWeek(n, e.getKey(), idx) && !isAfterThisWeek(today, nearest)) {
                nearest = nearest.plusWeeks(1);
            }
            return Optional.of(nearest);
        }
        return Optional.empty();
    }

    // "hoy", "manana", "pasado manana", "en N dias", "en N semanas"
    private static Optional<LocalDate> relative(String n, LocalDate today) {
        if (containsWord(n, "pasado manana")) {
            return Optional.of(today.plusDays(2));
        }
        Matcher weeks = Pattern.compile("en\\s+(\\d+|" + numberWordsAlt() + ")\\s+semanas?").matcher(n);
        if (weeks.find()) {
            return Optional.of(today.plusWeeks(amount(weeks.group(1))));
        }
        Matcher days = Pattern.compile("en\\s+(\\d+|" + numberWordsAlt() + ")\\s+dias?").matcher(n);
        if (days.find()) {
            return Optional.of(today.plusDays(amount(days.group(1))));
        }
        if (containsWord(n, "hoy")) {
            return Optional.of(today);
        }
        if (containsWord(n, "manana")) {
            return Optional.of(today.plusDays(1));
        }
        return Optional.empty();
    }

    private static Optional<LocalTime> findTime(String n) {
        Matcher m = Pattern.compile("a\\s+las\\s+(\\d{1,2})(?:[:.h](\\d{2}))?").matcher(n);
        if (!m.find()) {
            return Optional.empty();
        }
        int hour = Integer.parseInt(m.group(1));
        int minute = m.group(2) != null ? Integer.parseInt(m.group(2)) : 0;
        if (hour > 23 || minute > 59) {
            return Optional.empty();
        }
        String tail = n.substring(m.end());
        if (hour < 12 && (tail.startsWith(" de la tarde") || tail.startsWith(" de la noche"))) {
            hour += 12;
        }
        return Optional.of(LocalTime.of(hour, minute));
    }

    private static LocalDate nearestFutureWeekday(LocalDate today, DayOfWeek target) {
        int diff = (target.getValue() - today.getDayOfWeek().getValue() + 7) % 7;
        return today.plusDays(diff == 0 ? 7 : diff);
    }

    private static boolean isAfterThisWeek(LocalDate today, LocalDate date) {
        LocalDate sunday = today.plusDays(7 - today.getDayOfWeek().getValue());
        return date.isAfter(sunday);
    }

    private static boolean mentionsNextWeek(String n, String weekday, int idx) {
        String around = n.substring(Math.max(0, idx - 12),
                Math.min(n.length(), idx + weekday.length() + 14));
        return around.contains("que viene") || around.contains("proximo")
                || around.contains("proxima") || around.contains("siguiente");
    }

    private static Optional<LocalDate> rollForward(LocalDate today, int month, int day) {
        Optional<LocalDate> d = safeDate(today.getYear(), month, day);
        if (d.isPresent() && d.get().isBefore(today)) {
            return safeDate(today.getYear() + 1, month, day);
        }
        return d;
    }

    private static Optional<LocalDate> safeDate(int year, int month, int day) {
        try {
            return Optional.of(LocalDate.of(year, month, day));
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    private static int amount(String token) {
        return token.matches("\\d+") ? Integer.parseInt(token) : NUMBER_WORDS.getOrDefault(token, 1);
    }

    private static String numberWordsAlt() {
        return String.join("|", NUMBER_WORDS.keySet());
    }

    private static boolean containsWord(String n, String word) {
        return indexOfWord(n, word) >= 0;
    }

    private static int indexOfWord(String n, String word) {
        Matcher m = Pattern.compile("(?<![a-z0-9])" + Pattern.quote(word) + "(?![a-z0-9])").matcher(n);
        return m.find() ? m.start() : -1;
    }

    /** Minúsculas, sin acentos (ñ→n, é→e…), espacios colapsados. */
    private static String normalize(String text) {
        String lower = text.toLowerCase();
        String stripped = Normalizer.normalize(lower, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return stripped.replaceAll("\\s+", " ").trim();
    }
}
