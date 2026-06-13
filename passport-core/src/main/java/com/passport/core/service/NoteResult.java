package com.passport.core.service;

/**
 * Resultado de crear una nota.
 *
 * @param relativePath ruta de la nota dentro del repo, p. ej. {@code notes/2026-06-13 1730 - Cálculo - Tema.md}.
 * @param subjectName  nombre de la asignatura, o {@code null} si la nota no llevaba.
 */
public record NoteResult(String relativePath, String subjectName) implements Outcome {
}
