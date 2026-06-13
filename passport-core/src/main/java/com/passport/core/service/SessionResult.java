package com.passport.core.service;

/**
 * Resultado de planificar una sesión de estudio: se crearon dos ficheros enlazados
 * (la sesión y su evento de calendario).
 *
 * @param sessionId      UUID de la sesión.
 * @param eventId        UUID del evento de calendario enlazado.
 * @param subjectName    nombre de la asignatura, o {@code null} (sesión libre).
 * @param subjectCreated {@code true} si la asignatura no existía y se creó.
 * @param startUtc       inicio previsto en UTC ISO.
 * @param plannedMin     minutos planificados.
 */
public record SessionResult(
        String sessionId,
        String eventId,
        String subjectName,
        boolean subjectCreated,
        String startUtc,
        int plannedMin) implements Outcome {
}
