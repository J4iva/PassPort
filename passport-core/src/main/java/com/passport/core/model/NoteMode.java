package com.passport.core.model;

/**
 * Origen del contenido de una nota.
 *
 * <ul>
 *   <li>{@link #DICTATED}: el usuario aporta el contenido; el modelo solo lo limpia/estructura.
 *       Información fiable (la pone el usuario).</li>
 *   <li>{@link #ELABORATED}: el modelo REDACTA los apuntes desde su conocimiento. Útil pero
 *       NO fiable con un modelo pequeño → la nota se marca como IA y se revisa.</li>
 * </ul>
 */
public enum NoteMode {
    DICTATED,
    ELABORATED
}
