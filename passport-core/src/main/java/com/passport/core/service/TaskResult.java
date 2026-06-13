package com.passport.core.service;

/**
 * Resultado de crear una tarea: lo que se escribió y subió al repo. Sirve para
 * informar al usuario tras la confirmación.
 *
 * @param eventId        UUID del evento/tarea creado.
 * @param title          título final (ya con prefijo {@code [T] }).
 * @param subjectName    nombre de la asignatura asociada.
 * @param subjectCreated {@code true} si la asignatura no existía y se creó.
 * @param dueUtc         fecha de entrega en UTC ISO.
 */
public record TaskResult(
        String eventId,
        String title,
        String subjectName,
        boolean subjectCreated,
        String dueUtc) implements Outcome {
}
