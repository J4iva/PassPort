package com.passport.core.model;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Intención estructurada y ya validada que produce el LLM a partir del texto del
 * usuario. El modelo NUNCA escribe ficheros ni genera UUID/rutas: solo rellena
 * estos campos (regla de seguridad §8.2 de passport-integration.md).
 *
 * @param type        qué crear (Fase 1: siempre {@link IntentType#TASK}).
 * @param title       título legible de la tarea, SIN el prefijo {@code [T]} (lo añade el código).
 * @param subjectName nombre de la asignatura tal como lo dijo el usuario (puede ser {@code null}).
 * @param dueLocal    fecha/hora de entrega en hora LOCAL del usuario (se convierte a UTC al escribir).
 * @param confidence  confianza del modelo en [0,1]; el frontend decide el umbral.
 */
public record Intent(
        IntentType type,
        String title,
        String subjectName,
        LocalDateTime dueLocal,
        double confidence) {

    public Intent {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(title, "title");
    }

    /** ¿Hay asignatura asociada (no nula ni vacía)? */
    public boolean hasSubject() {
        return subjectName != null && !subjectName.isBlank();
    }
}
