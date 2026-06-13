package com.passport.core.model;

import java.util.Objects;

/**
 * Intención de crear una <b>nota de clase</b> (§6.1). Referencia la asignatura por NOMBRE
 * (no por id) y no tiene fecha de entrega: su fecha es "ahora".
 *
 * @param topic       tema corto de la nota (va en el nombre de fichero y en el título).
 * @param subjectName nombre de la asignatura, o {@code null} si no se menciona (opcional).
 * @param body        cuerpo en Markdown (los "apuntes").
 * @param mode        origen del contenido: dictado por el usuario o redactado por la IA.
 * @param doubts      (modo elaborar) puntos a verificar/contrastar; va en {@code ## Dudas}. Opcional.
 * @param confidence  confianza del modelo en [0,1].
 */
public record NoteIntent(
        String topic,
        String subjectName,
        String body,
        NoteMode mode,
        String doubts,
        double confidence) implements Intent {

    public NoteIntent {
        Objects.requireNonNull(topic, "topic");
        if (mode == null) {
            mode = NoteMode.DICTATED;
        }
    }

    /** ¿La redactó la IA (modo elaborar)? */
    public boolean aiGenerated() {
        return mode == NoteMode.ELABORATED;
    }
}
