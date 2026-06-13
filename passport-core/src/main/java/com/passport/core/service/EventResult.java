package com.passport.core.service;

/**
 * Resultado de crear un evento de calendario.
 *
 * @param eventId        UUID del evento creado.
 * @param title          título del evento.
 * @param subjectName    nombre de la asignatura asociada, o {@code null}.
 * @param subjectCreated {@code true} si la asignatura no existía y se creó.
 * @param startUtc       inicio en UTC ISO.
 * @param endUtc         fin en UTC ISO.
 * @param allDay         {@code true} si es de día completo.
 */
public record EventResult(
        String eventId,
        String title,
        String subjectName,
        boolean subjectCreated,
        String startUtc,
        String endUtc,
        boolean allDay) implements Outcome {
}
