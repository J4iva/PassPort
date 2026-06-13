package com.passport.core.service;

import com.passport.core.model.EventIntent;
import com.passport.core.model.EventRecord;
import com.passport.core.repo.GitException;
import com.passport.core.repo.GitGateway;
import com.passport.core.repo.RepoWriter;
import com.passport.core.repo.SubjectResolver;
import com.passport.core.util.IsoUtc;
import com.passport.core.util.ValidationException;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * Crea un evento de calendario normal (§6.4) a partir de un {@link EventIntent} confirmado.
 * Como una tarea pero sin el prefijo {@code [T]}.
 */
public final class EventWriter {

    /** Duración por defecto cuando hay inicio con hora pero no fin. */
    private static final int DEFAULT_DURATION_MIN = 60;

    private final GitGateway git;
    private final ZoneId zone;
    private final RepoWriter repo = new RepoWriter();
    private final SubjectResolver subjects = new SubjectResolver();

    public EventWriter(GitGateway git, ZoneId zone) {
        this.git = git;
        this.zone = zone;
    }

    public EventResult createEvent(EventIntent intent) throws GitException {
        if (intent.startLocal() == null) {
            throw new ValidationException("El evento necesita una fecha/hora de inicio");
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

            String startUtc;
            String endUtc;
            if (intent.allDay()) {
                // Día completo: de 00:00 a 23:59 (hora local) del día de inicio.
                LocalDateTime day = intent.startLocal().toLocalDate().atStartOfDay();
                startUtc = IsoUtc.fromLocal(day, zone);
                endUtc = IsoUtc.fromLocal(day.toLocalDate().atTime(23, 59), zone);
            } else {
                startUtc = IsoUtc.fromLocal(intent.startLocal(), zone);
                LocalDateTime end = intent.endLocal() != null
                        ? intent.endLocal()
                        : intent.startLocal().plusMinutes(DEFAULT_DURATION_MIN);
                endUtc = IsoUtc.fromLocal(end, zone);
            }

            EventRecord event = EventRecord.event(
                    intent.title(), subjectId, startUtc, endUtc, intent.allDay(), IsoUtc.now());
            repo.writeEvent(wt, event);

            git.commitAllAndPush("PassPort: evento " + event.title());

            return new EventResult(event.id(), event.title(), subjectName, created, startUtc, endUtc, intent.allDay());
        } catch (IOException e) {
            throw new UncheckedIOException("Error escribiendo el evento", e);
        }
    }
}
