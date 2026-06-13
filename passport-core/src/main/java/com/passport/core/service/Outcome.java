package com.passport.core.service;

/**
 * Resultado de aplicar una intención: lo que se escribió y subió al repo. Es sellado:
 * un subtipo por tipo de cosa creada. El frontend lo usa para informar al usuario.
 */
public sealed interface Outcome permits TaskResult, NoteResult, EventResult, SessionResult {
}
