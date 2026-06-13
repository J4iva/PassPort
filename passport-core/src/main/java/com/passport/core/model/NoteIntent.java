package com.passport.core.model;

import java.util.Objects;

/**
 * Intención de crear una <b>nota de clase</b> (§6.1). A diferencia de una tarea, la nota
 * referencia la asignatura por NOMBRE (no por id) y no tiene fecha de entrega: su fecha es
 * "ahora".
 *
 * @param topic       tema corto de la nota (va en el nombre de fichero y en el título).
 * @param subjectName nombre de la asignatura, o {@code null} si no se menciona (opcional).
 * @param body        cuerpo en Markdown (los "apuntes") generado por el LLM.
 * @param confidence  confianza del modelo en [0,1].
 */
public record NoteIntent(
        String topic,
        String subjectName,
        String body,
        double confidence) implements Intent {

    public NoteIntent {
        Objects.requireNonNull(topic, "topic");
    }
}
