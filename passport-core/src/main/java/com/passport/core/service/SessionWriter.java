package com.passport.core.service;

import com.passport.core.model.EventRecord;
import com.passport.core.model.SessionIntent;
import com.passport.core.model.SessionRecord;
import com.passport.core.repo.GitException;
import com.passport.core.repo.GitGateway;
import com.passport.core.repo.RepoWriter;
import com.passport.core.repo.SubjectResolver;
import com.passport.core.util.IsoUtc;
import com.passport.core.util.Uuids;
import com.passport.core.util.ValidationException;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.ZoneId;

/**
 * Planifica una sesión de estudio (§6.3): escribe DOS ficheros enlazados en el mismo push —
 * la sesión ({@code data/sessions/<id>.json}) y su evento de calendario
 * ({@code data/events/<id>.json}) — con referencias cruzadas generadas por el código:
 * {@code session.event_id == event.id} y {@code event.source_session_id == session.id}.
 */
public final class SessionWriter {

    /** Duración por defecto de una sesión cuando el usuario no la indica. */
    private static final int DEFAULT_PLANNED_MIN = 50;

    private final GitGateway git;
    private final ZoneId zone;
    private final Clock clock;
    private final RepoWriter repo = new RepoWriter();
    private final SubjectResolver subjects = new SubjectResolver();

    public SessionWriter(GitGateway git, ZoneId zone) {
        this(git, zone, Clock.system(zone));
    }

    /** Constructor de paquete con reloj inyectable para tests. */
    SessionWriter(GitGateway git, ZoneId zone, Clock clock) {
        this.git = git;
        this.zone = zone;
        this.clock = clock;
    }

    public SessionResult createSession(SessionIntent intent) throws GitException {
        if (intent.startLocal() == null) {
            throw new ValidationException("La sesión necesita una hora de inicio");
        }

        git.update();
        Path wt = git.workTree();
        try {
            repo.ensureManifest(wt);

            String subjectName = intent.hasSubject() ? intent.subjectName().trim() : null;
            String subjectId = null;
            boolean created = false;
            if (subjectName != null) {
                SubjectResolver.Resolved s = subjects.resolveOrCreate(wt, subjectName, repo);
                subjectId = s.id();
                created = s.created();
            }

            int plannedMin = intent.plannedMin() > 0 ? intent.plannedMin() : DEFAULT_PLANNED_MIN;
            String startUtc = IsoUtc.fromLocal(intent.startLocal(), zone);
            String endUtc = IsoUtc.fromLocal(intent.startLocal().plusMinutes(plannedMin), zone);
            String now = IsoUtc.now(clock);

            // Referencias cruzadas: el código fija ambos UUID antes de construir los registros.
            String sessionId = Uuids.newId();
            String title = subjectName != null ? "Sesión: " + subjectName : "Sesión de estudio";
            EventRecord event = EventRecord.sessionEvent(title, subjectId, startUtc, endUtc, sessionId, now);
            SessionRecord session = SessionRecord.planned(
                    sessionId, subjectId, intent.topic(), plannedMin, startUtc, event.id(), now);

            // Mismo push: ambos ficheros entran juntos (evita huérfanos).
            repo.writeSession(wt, session);
            repo.writeEvent(wt, event);
            git.commitAllAndPush("PassPort: sesión " + title);

            return new SessionResult(sessionId, event.id(), subjectName, created, startUtc, plannedMin);
        } catch (IOException e) {
            throw new UncheckedIOException("Error escribiendo la sesión", e);
        }
    }
}
