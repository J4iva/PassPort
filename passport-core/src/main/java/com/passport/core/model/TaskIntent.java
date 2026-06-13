package com.passport.core.model;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Intención de crear una <b>tarea</b> (entrega/deadline).
 *
 * @param title       título legible de la tarea, SIN el prefijo {@code [T]} (lo añade el código).
 * @param subjectName nombre de la asignatura (las tareas DEBEN llevarla, §6.2).
 * @param dueLocal    fecha/hora de entrega en hora LOCAL del usuario (se convierte a UTC al escribir).
 * @param confidence  confianza del modelo en [0,1].
 */
public record TaskIntent(
        String title,
        String subjectName,
        LocalDateTime dueLocal,
        double confidence) implements Intent {

    public TaskIntent {
        Objects.requireNonNull(title, "title");
    }
}
