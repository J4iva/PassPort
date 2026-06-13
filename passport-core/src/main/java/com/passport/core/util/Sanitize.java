package com.passport.core.util;

import java.util.Locale;

/**
 * Saneo de texto que acabará en nombres de fichero (notas) o en tags. Réplica de
 * las reglas de PASS (§6.1 del doc): elimina caracteres prohibidos, colapsa
 * espacios y trunca a 80. Fase 1 (solo tareas) aún no escribe notas, pero el
 * núcleo lo expone porque la app futura sí lo necesitará.
 */
public final class Sanitize {

    /** Caracteres prohibidos en nombres de nota/fichero por PASS. */
    private static final String FORBIDDEN = "\\/:*?\"<>|#^[]";

    private static final int MAX_LEN = 80;

    private Sanitize() {
    }

    /** Limpia un fragmento para usarlo en un nombre de fichero seguro. */
    public static String forFilename(String input) {
        if (input == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (FORBIDDEN.indexOf(c) < 0 && c >= ' ') {
                sb.append(c);
            }
        }
        String collapsed = sb.toString().trim().replaceAll("\\s+", " ");
        return collapsed.length() > MAX_LEN ? collapsed.substring(0, MAX_LEN).trim() : collapsed;
    }

    /** Convierte un nombre de asignatura en su tag: minúsculas, espacios→guiones. */
    public static String toTag(String input) {
        if (input == null) {
            return "";
        }
        return input.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", "-");
    }

    /**
     * Colapsa a una sola línea: elimina caracteres de control (incluidos saltos de línea)
     * y espacios repetidos. Se usa para meter texto del usuario/LLM en el frontmatter YAML
     * sin poder romperlo ni inyectar líneas (§8: saneo de entrada externa).
     */
    public static String oneLine(String input) {
        if (input == null) {
            return "";
        }
        return input.replaceAll("\\p{Cntrl}", " ").replaceAll("\\s+", " ").trim();
    }
}
