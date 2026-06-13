package com.passport.core.model;

/**
 * Tipo de cosa que el usuario quiere crear en PASS.
 *
 * <p>Fase 1 solo implementa {@link #TASK}. Los demás valores quedan reservados
 * para futuras fases (eventos, notas, sesiones) y NO deben procesarse todavía.
 */
public enum IntentType {
    TASK,
    EVENT,
    NOTE,
    SESSION
}
