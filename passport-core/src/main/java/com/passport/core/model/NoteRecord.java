package com.passport.core.model;

import com.passport.core.util.Sanitize;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Una nota de clase tal como se escribe en {@code notes/<...>.md} (§6.1 del doc), con
 * frontmatter + cuerpo. Réplica del formato que escribe PASS (verificado contra
 * {@code core/src/notes/VaultService.cpp}).
 *
 * <p>Importante: las fechas de una nota van en hora LOCAL (no UTC), a diferencia de los
 * registros de {@code data/}. La nota referencia la asignatura por NOMBRE, no por id.
 *
 * @param created     fecha/hora de creación, en hora local del usuario.
 * @param subjectName nombre de la asignatura, o {@code null}/vacío si no tiene.
 * @param topic       tema (va en el nombre de fichero y en el encabezado).
 * @param body        cuerpo en Markdown (apuntes).
 */
public record NoteRecord(
        LocalDateTime created,
        String subjectName,
        String topic,
        String body) {

    // Hora local, NO UTC: nombre de fichero, frontmatter ISO sin Z, y línea humana.
    private static final DateTimeFormatter FILE_DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HHmm");
    private static final DateTimeFormatter CREATED_ISO = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");
    private static final DateTimeFormatter HUMAN = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    public boolean hasSubject() {
        return subjectName != null && !subjectName.isBlank();
    }

    /**
     * Nombre de fichero (sin extensión ni sufijo de colisión):
     * {@code YYYY-MM-DD HHmm - <Asignatura> - <Tema>} (sin asignatura: {@code ... - <Tema>}).
     * Asignatura y tema se sanean con la regla de §6.1 ({@link Sanitize#forFilename}).
     */
    public String fileStem() {
        String date = FILE_DATE.format(created);
        String topicSan = Sanitize.forFilename(topic);
        if (hasSubject()) {
            return date + " - " + Sanitize.forFilename(subjectName) + " - " + topicSan;
        }
        return date + " - " + topicSan;
    }

    /** Renderiza el fichero Markdown completo (frontmatter + cuerpo) exacto de §6.1. */
    public String toMarkdown() {
        StringBuilder sb = new StringBuilder();
        sb.append("---\n");
        sb.append("created: ").append(CREATED_ISO.format(created)).append('\n');
        sb.append("app: pass\n");
        if (hasSubject()) {
            sb.append("subject: ").append(Sanitize.oneLine(subjectName)).append('\n');
            sb.append("tags: [pass, ").append(Sanitize.toTag(subjectName)).append("]\n");
        } else {
            sb.append("tags: [pass]\n");
        }
        sb.append("---\n\n");
        sb.append("# ").append(Sanitize.oneLine(topic)).append("\n\n");
        if (hasSubject()) {
            sb.append("> Asignatura: ").append(Sanitize.oneLine(subjectName))
                    .append(" · Creada: ").append(HUMAN.format(created)).append("\n\n");
        } else {
            sb.append("> Creada: ").append(HUMAN.format(created)).append("\n\n");
        }
        sb.append("## Apuntes\n\n");
        sb.append(body == null ? "" : body.strip()).append("\n\n");
        sb.append("## Dudas\n");
        return sb.toString();
    }
}
