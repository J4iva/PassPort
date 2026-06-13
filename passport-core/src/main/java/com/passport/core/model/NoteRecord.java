package com.passport.core.model;

import com.passport.core.util.Sanitize;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Una nota de clase tal como se escribe en {@code notes/<...>.md} (§6.1 del doc), con
 * frontmatter + cuerpo. Réplica del formato que escribe PASS (verificado contra
 * {@code core/src/notes/VaultService.cpp}).
 *
 * <p>Las fechas van en hora LOCAL (no UTC). La nota referencia la asignatura por NOMBRE.
 * Si la redactó la IA ({@code aiGenerated}), se marca con tag {@code ia-generada}, un banner
 * de aviso y la sección {@code ## Dudas} con lo que conviene contrastar.
 *
 * @param created     fecha/hora de creación, en hora local del usuario.
 * @param subjectName nombre de la asignatura, o {@code null}/vacío si no tiene.
 * @param topic       tema (encabezado y nombre de fichero).
 * @param body        cuerpo en Markdown (apuntes).
 * @param aiGenerated {@code true} si el contenido lo redactó la IA → se marca y avisa.
 * @param doubts      dudas/puntos a verificar (modo IA); van en {@code ## Dudas}. Opcional.
 */
public record NoteRecord(
        LocalDateTime created,
        String subjectName,
        String topic,
        String body,
        boolean aiGenerated,
        String doubts) {

    private static final DateTimeFormatter FILE_DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HHmm");
    private static final DateTimeFormatter CREATED_ISO = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");
    private static final DateTimeFormatter HUMAN = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    /** Nota dictada por el usuario (sin marcas de IA). */
    public static NoteRecord dictated(LocalDateTime created, String subjectName, String topic, String body) {
        return new NoteRecord(created, subjectName, topic, body, false, null);
    }

    public boolean hasSubject() {
        return subjectName != null && !subjectName.isBlank();
    }

    /**
     * Nombre de fichero (sin extensión ni sufijo de colisión):
     * {@code YYYY-MM-DD HHmm - <Asignatura> - <Tema>} (sin asignatura: {@code ... - <Tema>}).
     */
    public String fileStem() {
        String date = FILE_DATE.format(created);
        String topicSan = Sanitize.forFilename(topic);
        if (hasSubject()) {
            return date + " - " + Sanitize.forFilename(subjectName) + " - " + topicSan;
        }
        return date + " - " + topicSan;
    }

    /** Renderiza el fichero Markdown completo (frontmatter + cuerpo). */
    public String toMarkdown() {
        StringBuilder sb = new StringBuilder();
        sb.append("---\n");
        sb.append("created: ").append(CREATED_ISO.format(created)).append('\n');
        sb.append("app: pass\n");
        if (hasSubject()) {
            sb.append("subject: ").append(Sanitize.oneLine(subjectName)).append('\n');
        }
        sb.append("tags: [").append(tags()).append("]\n");
        sb.append("---\n\n");
        sb.append("# ").append(Sanitize.oneLine(topic)).append("\n\n");
        if (aiGenerated) {
            sb.append("> ⚠️ Borrador generado por IA — revisar antes de fiarte.\n\n");
        }
        if (hasSubject()) {
            sb.append("> Asignatura: ").append(Sanitize.oneLine(subjectName))
                    .append(" · Creada: ").append(HUMAN.format(created)).append("\n\n");
        } else {
            sb.append("> Creada: ").append(HUMAN.format(created)).append("\n\n");
        }
        sb.append("## Apuntes\n\n");
        sb.append(body == null ? "" : body.strip()).append("\n\n");
        sb.append("## Dudas\n");
        if (doubts != null && !doubts.isBlank()) {
            sb.append('\n').append(doubts.strip()).append('\n');
        }
        return sb.toString();
    }

    /** Lista de tags: {@code pass}, el de la asignatura (si hay) y {@code ia-generada} (si IA). */
    private String tags() {
        StringBuilder t = new StringBuilder("pass");
        if (hasSubject()) {
            t.append(", ").append(Sanitize.toTag(subjectName));
        }
        if (aiGenerated) {
            t.append(", ia-generada");
        }
        return t.toString();
    }
}
