package com.passport.core.util;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UtilTest {

    @Test
    void uuidGeneratedIsValidAndLowercase() {
        String id = Uuids.newId();
        assertTrue(Uuids.isValid(id), id);
        assertEquals(id.toLowerCase(), id);
    }

    @Test
    void uuidRejectsBracesUppercaseAndGarbage() {
        assertFalse(Uuids.isValid("{1b9d6bcd-bbfd-4b2d-9b5d-ab8dfbbd4bed}"));
        assertFalse(Uuids.isValid("1B9D6BCD-BBFD-4B2D-9B5D-AB8DFBBD4BED"));
        assertFalse(Uuids.isValid("not-a-uuid"));
        assertFalse(Uuids.isValid(null));
    }

    @Test
    void localTimeConvertsToUtcWithZ() {
        // Madrid en verano es UTC+2 → 22:00 local = 20:00Z
        LocalDateTime due = LocalDateTime.of(2026, 6, 20, 22, 0, 0);
        String utc = IsoUtc.fromLocal(due, ZoneId.of("Europe/Madrid"));
        assertEquals("2026-06-20T20:00:00Z", utc);
        assertTrue(IsoUtc.isValid(utc));
    }

    @Test
    void isoValidatorRejectsNonUtcFormats() {
        assertFalse(IsoUtc.isValid("2026-06-20T20:00:00"));      // sin Z
        assertFalse(IsoUtc.isValid("2026-06-20 20:00:00Z"));     // sin T
        assertFalse(IsoUtc.isValid("2026-06-20T20:00:00+02:00")); // offset, no Z
    }

    @Test
    void sanitizeRemovesForbiddenCharsAndTruncates() {
        assertEquals("Calculo Integrales", Sanitize.forFilename("Calculo/ Integrales?"));
        assertEquals(80, Sanitize.forFilename("a".repeat(200)).length());
        assertEquals("base-de-datos", Sanitize.toTag("Base De Datos"));
    }
}
