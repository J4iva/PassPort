package com.passport.core.service;

import com.passport.core.model.EventRecord;
import com.passport.core.model.SubjectRecord;
import com.passport.core.model.TaskIntent;
import com.passport.core.repo.GitException;
import com.passport.core.repo.GitGateway;
import com.passport.core.repo.RepoWriter;
import com.passport.core.repo.SubjectResolver;
import com.passport.core.util.IsoUtc;
import com.passport.core.util.ValidationException;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.ZoneId;
import java.util.Optional;

/**
 * Orquesta el caso de crear una tarea en PASS a partir de un {@link TaskIntent} ya
 * confirmado por el usuario. Sigue el orden git de §7 del doc.
 *
 * <p>Importante: la confirmación humana (§8.3) ocurre en el frontend ANTES de
 * llamar a {@link #createTask(TaskIntent)}. Este método ya asume "sí, hazlo".
 */
public final class TaskWriter {

    private final GitGateway git;
    private final ZoneId zone;
    private final RepoWriter repo = new RepoWriter();
    private final SubjectResolver subjects = new SubjectResolver();

    /**
     * @param git  acceso al repo de sync.
     * @param zone zona horaria del usuario, para convertir la entrega a UTC.
     */
    public TaskWriter(GitGateway git, ZoneId zone) {
        this.git = git;
        this.zone = zone;
    }

    /**
     * Crea (o actualiza) la tarea y la sube al repo.
     *
     * @throws ValidationException si la intención no es una tarea válida (p. ej. sin asignatura).
     * @throws GitException        si falla alguna operación git.
     */
    public TaskResult createTask(TaskIntent intent) throws GitException {
        if (!intent.hasSubject()) {
            // §6.2: una tarea DEBE llevar asignatura. No adivinamos una.
            throw new ValidationException("La tarea necesita una asignatura y no se indicó ninguna");
        }
        if (intent.dueLocal() == null) {
            throw new ValidationException("La tarea necesita una fecha de entrega");
        }

        // 1) Traer lo último y resolver el subject_id contra el repo recién traído.
        git.update();
        Path wt = git.workTree();
        try {
            repo.ensureManifest(wt);

            // 2) Resolver o crear la asignatura (en el mismo push, §4).
            String subjectName = intent.subjectName().trim();
            Optional<SubjectRecord> existing = subjects.findByName(wt, subjectName);
            String subjectId;
            boolean created;
            if (existing.isPresent()) {
                subjectId = existing.get().id();
                created = false;
            } else {
                SubjectRecord s = SubjectRecord.create(subjectName);
                repo.writeSubject(wt, s);
                subjectId = s.id();
                created = true;
            }

            // 3) Construir y escribir la tarea (UUID y prefijo [T] los pone el código).
            String dueUtc = IsoUtc.fromLocal(intent.dueLocal(), zone);
            EventRecord task = EventRecord.task(intent.title(), subjectId, dueUtc, IsoUtc.now());
            repo.writeEvent(wt, task);

            // 4) Publicar.
            git.commitAllAndPush("PassPort: tarea " + task.title());

            return new TaskResult(task.id(), task.title(), subjectName, created, dueUtc);
        } catch (IOException e) {
            throw new UncheckedIOException("Error escribiendo ficheros del repo", e);
        }
    }
}
