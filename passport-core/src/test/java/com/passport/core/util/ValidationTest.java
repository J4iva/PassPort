package com.passport.core.util;

import com.passport.core.model.EventRecord;
import com.passport.core.model.SubjectRecord;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ValidationTest {

    private static final String GOOD_ID = "a1b2c3d4-1111-4222-8333-444455556666";
    private static final String GOOD_TS = "2026-06-13T17:30:00Z";

    @Test
    void acceptsWellFormedRecords() {
        assertDoesNotThrow(() -> Validation.checkSubject(
                new SubjectRecord(GOOD_ID, "Cálculo", "", false, GOOD_TS)));
        assertDoesNotThrow(() -> Validation.checkEvent(
                new EventRecord(GOOD_ID, "[T] x", "", GOOD_TS, GOOD_TS, false, "", null, null, GOOD_TS)));
    }

    @Test
    void rejectsBadUuid() {
        assertThrows(ValidationException.class, () -> Validation.checkSubject(
                new SubjectRecord("NOT-UUID", "Cálculo", "", false, GOOD_TS)));
    }

    @Test
    void rejectsNonUtcDate() {
        assertThrows(ValidationException.class, () -> Validation.checkEvent(
                new EventRecord(GOOD_ID, "x", "", "2026-06-13T17:30:00", GOOD_TS, false, "", null, null, GOOD_TS)));
    }

    @Test
    void rejectsBlankSubjectName() {
        assertThrows(ValidationException.class, () -> Validation.checkSubject(
                new SubjectRecord(GOOD_ID, "  ", "", false, GOOD_TS)));
    }

    @Test
    void rejectsOversizeRecord() {
        String huge = "x".repeat(300 * 1024);
        assertThrows(ValidationException.class, () -> Validation.checkEvent(
                new EventRecord(GOOD_ID, huge, "", GOOD_TS, GOOD_TS, false, "", null, null, GOOD_TS)));
    }
}
