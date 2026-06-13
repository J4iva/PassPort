package com.passport.core.service;

import com.passport.core.model.EventIntent;
import com.passport.core.model.Intent;
import com.passport.core.model.NoteIntent;
import com.passport.core.model.SessionIntent;
import com.passport.core.model.TaskIntent;
import com.passport.core.repo.GitException;
import com.passport.core.repo.GitGateway;
import com.passport.core.util.ValidationException;

import java.time.ZoneId;

/**
 * Router de intención: recibe una {@link Intent} ya confirmada y la despacha al writer
 * adecuado según su tipo. Es el punto único de entrada del núcleo para "aplicar" lo que el
 * usuario pidió; el frontend (Telegram hoy, Android mañana) solo llama a {@link #apply}.
 */
public final class PassportService {

    private final TaskWriter taskWriter;
    private final NoteWriter noteWriter;
    private final EventWriter eventWriter;
    private final SessionWriter sessionWriter;

    public PassportService(GitGateway git, ZoneId zone) {
        this.taskWriter = new TaskWriter(git, zone);
        this.noteWriter = new NoteWriter(git, zone);
        this.eventWriter = new EventWriter(git, zone);
        this.sessionWriter = new SessionWriter(git, zone);
    }

    /**
     * Escribe en el repo lo que corresponda al tipo de intención.
     *
     * @return un {@link Outcome} con lo creado, para informar al usuario.
     * @throws GitException si falla alguna operación git.
     */
    public Outcome apply(Intent intent) throws GitException {
        if (intent instanceof TaskIntent task) {
            return taskWriter.createTask(task);
        }
        if (intent instanceof NoteIntent note) {
            return noteWriter.createNote(note);
        }
        if (intent instanceof EventIntent event) {
            return eventWriter.createEvent(event);
        }
        if (intent instanceof SessionIntent session) {
            return sessionWriter.createSession(session);
        }
        throw new ValidationException("Tipo de intención no soportado: " + intent.getClass().getSimpleName());
    }
}
