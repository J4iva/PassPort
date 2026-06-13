package com.passport.core.model;

import java.time.LocalDateTime;

/**
 * Intención de planificar una <b>sesión de estudio</b> (§6.3). Genera una sesión y un
 * evento de calendario enlazados.
 *
 * @param subjectName nombre de la asignatura, o {@code null} (sesión libre).
 * @param topic       tema a estudiar, o {@code null}.
 * @param startLocal  inicio previsto en hora local del usuario.
 * @param plannedMin  minutos planificados; {@code <= 0} → el writer aplica el valor por defecto.
 * @param confidence  confianza del modelo en [0,1].
 */
public record SessionIntent(
        String subjectName,
        String topic,
        LocalDateTime startLocal,
        int plannedMin,
        double confidence) implements Intent {
}
