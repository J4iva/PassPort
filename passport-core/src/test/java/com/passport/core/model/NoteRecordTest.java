package com.passport.core.model;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NoteRecordTest {

    private static final LocalDateTime WHEN = LocalDateTime.of(2026, 6, 13, 17, 30, 0);

    @Test
    void markdownWithSubjectMatchesPassFormat() {
        NoteRecord n = NoteRecord.dictated(WHEN, "Cálculo", "Integrales por partes", "Contenido de prueba.");
        String expected =
                "---\n"
                + "created: 2026-06-13T17:30:00\n"
                + "app: pass\n"
                + "subject: Cálculo\n"
                + "tags: [pass, cálculo]\n"
                + "---\n\n"
                + "# Integrales por partes\n\n"
                + "> Asignatura: Cálculo · Creada: 13/06/2026 17:30\n\n"
                + "## Apuntes\n\n"
                + "Contenido de prueba.\n\n"
                + "## Dudas\n";
        assertEquals(expected, n.toMarkdown());
        assertEquals("2026-06-13 1730 - Cálculo - Integrales por partes", n.fileStem());
    }

    @Test
    void markdownWithoutSubjectOmitsSubjectAndTag() {
        NoteRecord n = NoteRecord.dictated(WHEN, null, "Repaso general", "x");
        String expected =
                "---\n"
                + "created: 2026-06-13T17:30:00\n"
                + "app: pass\n"
                + "tags: [pass]\n"
                + "---\n\n"
                + "# Repaso general\n\n"
                + "> Creada: 13/06/2026 17:30\n\n"
                + "## Apuntes\n\n"
                + "x\n\n"
                + "## Dudas\n";
        assertEquals(expected, n.toMarkdown());
        assertEquals("2026-06-13 1730 - Repaso general", n.fileStem());
    }

    @Test
    void sanitizesForbiddenCharsInFilename() {
        NoteRecord n = NoteRecord.dictated(WHEN, "Cálculo/Avanzado", "Tema: con? chars", "x");
        assertEquals("2026-06-13 1730 - CálculoAvanzado - Tema con chars", n.fileStem());
    }

    @Test
    void frontmatterCannotBeBrokenByNewlines() {
        NoteRecord n = NoteRecord.dictated(WHEN, "Mate\nmáticas", "Tema\ncon salto", "cuerpo");
        String md = n.toMarkdown();
        // El salto de línea no debe poder romper el YAML ni el encabezado.
        assertTrue(md.contains("subject: Mate máticas\n"), md);
        assertTrue(md.contains("# Tema con salto\n"), md);
    }

    @Test
    void aiNoteHasTagBannerAndFilledDoubts() {
        NoteRecord n = new NoteRecord(WHEN, "Tecnología", "Puertas lógicas",
                "Una puerta AND devuelve 1 si ambas entradas son 1.", true, "Verificar la tabla de XOR.");
        String md = n.toMarkdown();
        assertTrue(md.contains("tags: [pass, tecnología, ia-generada]"), md);
        assertTrue(md.contains("> ⚠️ Borrador generado por IA"), md);
        assertTrue(md.contains("## Dudas\n\nVerificar la tabla de XOR."), md);
    }

    @Test
    void dictatedNoteHasNoAiMarks() {
        String md = NoteRecord.dictated(WHEN, "Cálculo", "Tema", "x").toMarkdown();
        assertFalse(md.contains("ia-generada"), md);
        assertFalse(md.contains("Borrador generado por IA"), md);
    }
}
