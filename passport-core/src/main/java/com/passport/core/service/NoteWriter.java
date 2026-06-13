package com.passport.core.service;

import com.passport.core.model.NoteIntent;
import com.passport.core.model.NoteRecord;
import com.passport.core.repo.GitException;
import com.passport.core.repo.GitGateway;
import com.passport.core.repo.RepoWriter;
import com.passport.core.util.ValidationException;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * Orquesta crear una nota de clase a partir de un {@link NoteIntent} ya confirmado.
 * Sigue el orden git de §7: traer lo último, escribir {@code notes/<...>.md} (a prueba de
 * colisión), commit y push.
 *
 * <p>A diferencia de {@link TaskWriter}, NO toca {@code data/subjects/}: las notas
 * referencian la asignatura por nombre (§4).
 */
public final class NoteWriter {

    private final GitGateway git;
    private final Clock clock;
    private final RepoWriter repo = new RepoWriter();

    /**
     * @param git  acceso al repo de sync.
     * @param zone zona horaria del usuario (la nota se fecha con la hora local "ahora").
     */
    public NoteWriter(GitGateway git, ZoneId zone) {
        this(git, Clock.system(zone));
    }

    /** Constructor de paquete con reloj inyectable para tests. */
    NoteWriter(GitGateway git, Clock clock) {
        this.git = git;
        this.clock = clock;
    }

    /**
     * Crea la nota y la sube al repo.
     *
     * @throws ValidationException si la nota no es válida (sin tema o sin contenido).
     * @throws GitException        si falla alguna operación git.
     */
    public NoteResult createNote(NoteIntent intent) throws GitException {
        if (intent.topic() == null || intent.topic().isBlank()) {
            throw new ValidationException("La nota necesita un tema");
        }
        if (intent.body() == null || intent.body().isBlank()) {
            throw new ValidationException("La nota no tiene contenido");
        }

        git.update();
        Path wt = git.workTree();
        try {
            repo.ensureManifest(wt);

            LocalDateTime now = LocalDateTime.now(clock);
            NoteRecord note = new NoteRecord(now, intent.subjectName(), intent.topic(), intent.body(),
                    intent.aiGenerated(), intent.doubts());
            Path written = repo.writeNote(wt, note);

            String relative = wt.relativize(written).toString().replace('\\', '/');
            git.commitAllAndPush("PassPort: nota " + note.topic());

            return new NoteResult(relative, intent.subjectName());
        } catch (IOException e) {
            throw new UncheckedIOException("Error escribiendo la nota", e);
        }
    }
}
