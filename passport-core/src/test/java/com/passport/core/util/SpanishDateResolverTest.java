package com.passport.core.util;

import com.passport.core.util.SpanishDateResolver.ResolvedDate;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpanishDateResolverTest {

    // 2026-06-13 es SÁBADO (el "hoy" del proyecto).
    private static final LocalDate SAT_13 = LocalDate.of(2026, 6, 13);
    private static final LocalDate MON_15 = LocalDate.of(2026, 6, 15);

    private static LocalDate date(String text, LocalDate today) {
        return SpanishDateResolver.resolve(text, today).orElseThrow().dateTime().toLocalDate();
    }

    @Test
    void viernesQueVieneFromSaturdayIsTheRealBugCase() {
        // El LLM ponía 17/06 (miércoles); lo correcto es 19/06 (viernes).
        assertEquals(LocalDate.of(2026, 6, 19), date("Entregar la práctica el viernes que viene", SAT_13));
    }

    @Test
    void plainWeekdayIsNearestFuture() {
        assertEquals(LocalDate.of(2026, 6, 19), date("el viernes", SAT_13));
    }

    @Test
    void mondayDistinguishesThisWeekFromNextWeek() {
        assertEquals(LocalDate.of(2026, 6, 19), date("el viernes", MON_15));          // esta semana
        assertEquals(LocalDate.of(2026, 6, 26), date("el viernes que viene", MON_15)); // la siguiente
    }

    @Test
    void relativeExpressions() {
        assertEquals(SAT_13, date("hoy", SAT_13));
        assertEquals(LocalDate.of(2026, 6, 14), date("mañana", SAT_13));
        assertEquals(LocalDate.of(2026, 6, 15), date("pasado mañana", SAT_13));
        assertEquals(LocalDate.of(2026, 6, 16), date("en 3 días", SAT_13));
        assertEquals(LocalDate.of(2026, 6, 20), date("en una semana", SAT_13));
    }

    @Test
    void absoluteDates() {
        assertEquals(LocalDate.of(2026, 6, 20), date("el 20/06", SAT_13));
        assertEquals(LocalDate.of(2026, 6, 20), date("el 20 de junio", SAT_13));
        assertEquals(LocalDate.of(2027, 1, 5), date("el 5 de enero", SAT_13)); // ya pasó este año → siguiente
    }

    @Test
    void parsesTime() {
        ResolvedDate r = SpanishDateResolver.resolve("mañana a las 22:30", SAT_13).orElseThrow();
        assertTrue(r.hasTime());
        assertEquals(LocalDateTime.of(2026, 6, 14, 22, 30), r.dateTime());

        ResolvedDate tarde = SpanishDateResolver.resolve("mañana a las 5 de la tarde", SAT_13).orElseThrow();
        assertEquals(LocalTime.of(17, 0), tarde.dateTime().toLocalTime());
    }

    @Test
    void dateOnlyHasNoTime() {
        ResolvedDate r = SpanishDateResolver.resolve("el viernes", SAT_13).orElseThrow();
        assertFalse(r.hasTime());
        assertEquals(LocalTime.MIDNIGHT, r.dateTime().toLocalTime());
    }

    @Test
    void noDateReturnsEmpty() {
        Optional<ResolvedDate> r = SpanishDateResolver.resolve("hazme unos apuntes de física", SAT_13);
        assertTrue(r.isEmpty());
    }
}
