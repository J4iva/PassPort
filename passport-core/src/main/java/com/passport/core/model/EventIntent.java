package com.passport.core.model;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Intención de crear un <b>evento de calendario</b> normal (§6.4): algo que ocurre a una
 * hora (clase, reunión, examen). Como una tarea pero SIN el prefijo {@code [T]}.
 *
 * @param title       título del evento.
 * @param subjectName nombre de la asignatura, o {@code null} (opcional).
 * @param startLocal  inicio en hora local del usuario.
 * @param endLocal    fin en hora local, o {@code null} (el writer pone inicio + 1 h).
 * @param allDay      {@code true} si es de día completo (sin hora concreta).
 * @param confidence  confianza del modelo en [0,1].
 */
public record EventIntent(
        String title,
        String subjectName,
        LocalDateTime startLocal,
        LocalDateTime endLocal,
        boolean allDay,
        double confidence) implements Intent {

    public EventIntent {
        Objects.requireNonNull(title, "title");
    }
}
