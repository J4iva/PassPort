package com.passport.core.model;

/**
 * Intención estructurada y validada que produce el LLM a partir del texto del usuario.
 * Es una interfaz <b>sellada</b>: cada tipo de cosa que PassPort puede crear es un
 * subtipo (Fase 2: {@link TaskIntent}, {@link NoteIntent}; eventos/sesiones en fases
 * posteriores). El router del núcleo despacha por subtipo.
 *
 * <p>Seguridad (§8.2): el modelo SOLO rellena campos de datos; jamás rutas, nombres de
 * fichero ni UUID. Esos los genera el código.
 */
public sealed interface Intent permits TaskIntent, NoteIntent, EventIntent, SessionIntent {

    /** Confianza del modelo en [0,1]; el frontend decide el umbral. */
    double confidence();

    /** Nombre de la asignatura tal como lo dijo el usuario (puede ser {@code null}). */
    String subjectName();

    /** ¿Hay asignatura asociada (no nula ni vacía)? */
    default boolean hasSubject() {
        return subjectName() != null && !subjectName().isBlank();
    }
}
