package com.passport.core.intent;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.passport.core.model.EventIntent;
import com.passport.core.model.Intent;
import com.passport.core.model.NoteIntent;
import com.passport.core.model.NoteMode;
import com.passport.core.model.SessionIntent;
import com.passport.core.model.TaskIntent;
import com.passport.core.util.SpanishDateResolver;
import com.passport.core.util.SpanishDateResolver.ResolvedDate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Convierte texto libre en una {@link Intent} usando un LLM pequeño a través de un
 * {@link TextGenerator} (Ollama en el bot, Gemma on-device en la app). TODA la lógica —prompt
 * cerrado, parseo del JSON, resolución determinista de fechas y construcción de la intención—
 * vive aquí, en el núcleo, y se reutiliza entre plataformas.
 *
 * <p>Seguridad (§8.2): el modelo SOLO devuelve campos de datos en JSON; jamás rutas, nombres de
 * fichero ni UUID. Aquí se parsea y valida; si el JSON no cuadra, se falla y se pide reformular en
 * vez de inventar. La salida del LLM se trata como entrada NO confiable.
 */
public final class LlmIntentExtractor implements IntentExtractor {

    private static final Locale ES = Locale.forLanguageTag("es-ES");
    private static final DateTimeFormatter LLM_DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm");
    private static final DateTimeFormatter LLM_DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    /**
     * JSON Schema de la clasificación. Cuando el {@link TextGenerator} soporta constrained decoding
     * (Gemma-3n on-device vía LiteRT-LM), fuerza la salida a UN objeto plano con un {@code type}
     * válido —matando el "vuelca el menú" por construcción— sin depender de que el modelo pequeño
     * obedezca el prompt. Es permisivo a propósito (campos por tipo opcionales): la validación fina
     * por tipo la sigue haciendo {@code toIntent}, y la red de seguridad del parser queda como
     * fallback para implementaciones que ignoran el esquema (p. ej. Ollama).
     */
    private static final String CLASSIFICATION_SCHEMA = """
            {
              "type": "object",
              "properties": {
                "type": {"type": "string", "enum": ["task", "event", "session", "note"]},
                "title": {"type": "string"},
                "subject": {"type": "string"},
                "due": {"type": "string"},
                "start": {"type": "string"},
                "end": {"type": "string"},
                "topic": {"type": "string"},
                "mode": {"type": "string", "enum": ["dictado", "elaborar"]},
                "planned_min": {"type": "integer"},
                "confidence": {"type": "number"}
              },
              "required": ["type"]
            }
            """;

    private final TextGenerator gen;
    private final ZoneId zone;

    public LlmIntentExtractor(TextGenerator gen, ZoneId zone) {
        this.gen = gen;
        this.zone = zone;
    }

    @Override
    public Intent extract(String userText) throws IntentException {
        if (userText == null || userText.isBlank()) {
            throw new IntentException("Mensaje vacío");
        }
        String raw = gen.generateJson(buildPrompt(userText), CLASSIFICATION_SCHEMA);
        JsonObject obj = parseModelJson(raw);
        return toIntent(obj, userText);
    }

    private String buildPrompt(String userText) {
        LocalDate today = LocalDate.now(zone);
        String weekday = today.getDayOfWeek().getDisplayName(TextStyle.FULL, ES);
        // Prompt cerrado: clasifica en 1 de 4 tipos y devuelve SOLO un objeto JSON PLANO.
        // Un modelo pequeño tiende a "rellenar el menú" (devolver los 4 esquemas anidados bajo sus
        // claves); por eso se insiste en UN solo objeto, se da el esquema como condicional por tipo
        // y se cierra con un ejemplo one-shot (un 1B imita el ejemplo mejor que sigue las reglas).
        return """
                Eres un asistente para una app de estudio. Clasifica el mensaje del usuario en UN
                solo tipo y devuelve SOLO un objeto JSON plano, sin texto extra ni vallas de código.

                Hoy es %s (%s), zona horaria del usuario: %s.

                Elige EXACTAMENTE UNO de estos tipos:
                - "task": algo que hay que ENTREGAR o HACER para una fecha (deadline, entrega).
                - "event": algo que OCURRE a una hora (clase, reunión, examen, cita).
                - "session": una SESIÓN de estudio/pomodoro que se quiere PLANIFICAR (con duración).
                - "note": CONTENIDO para recordar o estudiar. Elige el modo:
                    · mode="dictado": el usuario APORTA el contenido; tú solo lo limpias/organizas.
                    · mode="elaborar": el usuario PIDE que TÚ redactes/expliques el tema ("hazme
                      apuntes de…", "explícame X").

                REGLAS DE SALIDA (obligatorias):
                - Devuelve UN ÚNICO objeto JSON. Su PRIMER campo debe ser "type".
                - NO devuelvas varios tipos. NO anides objetos bajo claves "task"/"event"/"session"/"note".
                - Rellena cada campo con el valor REAL del mensaje (no copies estas descripciones).

                Claves según el "type" que elijas:
                - type=task → {"type":"task","title":"...","subject":"... o null","due":"YYYY-MM-DDTHH:MM o YYYY-MM-DD","confidence":0-1}
                - type=event → {"type":"event","title":"...","subject":"... o null","start":"YYYY-MM-DDTHH:MM o YYYY-MM-DD","end":"YYYY-MM-DDTHH:MM o null","confidence":0-1}
                - type=session → {"type":"session","subject":"... o null","topic":"... o null","start":"YYYY-MM-DDTHH:MM","planned_min":entero o null,"confidence":0-1}
                - type=note → {"type":"note","mode":"dictado|elaborar","topic":"tema corto","subject":"... o null","confidence":0-1}

                Ejemplo. Mensaje: "examen de química el lunes a las 9"
                Salida correcta (UN solo objeto, nada más):
                {"type":"event","title":"Examen de Química","subject":"Química","start":"2025-01-06T09:00","end":null,"confidence":0.9}

                Mensaje del usuario:
                %s
                """.formatted(today, weekday, zone, userText.strip());
    }

    private JsonObject parseModelJson(String modelOutput) throws IntentException {
        try {
            return JsonParser.parseString(extractJsonObject(modelOutput)).getAsJsonObject();
        } catch (Exception e) {
            throw new IntentException("El modelo no devolvió JSON válido", e);
        }
    }

    /**
     * Recorta al primer objeto JSON {@code { ... }} del texto. Ollama con {@code format:json}
     * ya devuelve JSON limpio, pero un modelo on-device puede envolverlo en texto o vallas de
     * código; nos quedamos con el objeto exterior.
     */
    private static String extractJsonObject(String raw) {
        if (raw == null) {
            return "";
        }
        String s = raw.trim();
        int start = s.indexOf('{');
        int end = s.lastIndexOf('}');
        return (start >= 0 && end > start) ? s.substring(start, end + 1) : s;
    }

    private Intent toIntent(JsonObject o, String userText) throws IntentException {
        String type = optString(o, "type");
        if (type == null) {
            // Red de seguridad: un modelo pequeño a veces ignora "elige UN tipo". Si anidó UN
            // único objeto con su propio "type" (p. ej. {"task":{...}}), lo desenvolvemos. Si
            // anidó VARIOS (volcó el menú entero), NO adivinamos —sería inventar (§8.2)— y
            // fallamos con un mensaje que delata justo ese fallo del modelo.
            List<JsonObject> nested = typedSubObjects(o);
            if (nested.size() == 1) {
                return toIntent(nested.get(0), userText);
            }
            if (nested.size() > 1) {
                throw new IntentException("El modelo no eligió un tipo (devolvió " + nested.size()
                        + " a la vez); reformula o usa un modelo mayor");
            }
            throw new IntentException("No pude clasificar el mensaje (falta el tipo)");
        }
        return switch (type.toLowerCase(Locale.ROOT)) {
            case "task" -> toTask(o, userText);
            case "note" -> toNote(o, userText);
            case "event" -> toEvent(o, userText);
            case "session" -> toSession(o, userText);
            default -> throw new IntentException("No pude clasificar el mensaje (tipo desconocido: " + type + ")");
        };
    }

    /**
     * Subobjetos del "menú" ({"task":{...},"event":{...},…}) que un modelo pequeño devuelve a veces
     * cuando no elige un tipo: los que cuelgan de una clave conocida y traen su propio "type".
     */
    private static List<JsonObject> typedSubObjects(JsonObject o) {
        List<JsonObject> out = new ArrayList<>();
        for (String key : new String[]{"task", "event", "session", "note"}) {
            if (o.has(key) && o.get(key).isJsonObject()) {
                JsonObject sub = o.getAsJsonObject(key);
                if (optString(sub, "type") != null) {
                    out.add(sub);
                }
            }
        }
        return out;
    }

    private TaskIntent toTask(JsonObject o, String userText) throws IntentException {
        String title = optString(o, "title");
        if (title == null || title.isBlank()) {
            throw new IntentException("No se identificó el título de la tarea");
        }
        Anchor anchor = combineDate(userText, parseDate(optString(o, "due")));
        if (anchor == null) {
            throw new IntentException("No se identificó la fecha de entrega");
        }
        // Una tarea sin hora vence al final del día (23:59 local).
        LocalDateTime due = anchor.hasTime()
                ? anchor.dateTime()
                : anchor.dateTime().toLocalDate().atTime(23, 59);
        return new TaskIntent(title.strip(), optString(o, "subject"), due, confidence(o));
    }

    /**
     * Una nota se construye en DOS pasos: la 1ª llamada (JSON) ya clasificó tema/asignatura/modo;
     * aquí una 2ª llamada genera el CUERPO como texto plano (un LLM redacta mejor texto libre que
     * metiendo Markdown largo dentro de un campo JSON, donde un modelo pequeño copia la descripción
     * o rompe el escape).
     */
    private NoteIntent toNote(JsonObject o, String userText) throws IntentException {
        String topic = optString(o, "topic");
        if (topic == null || topic.isBlank()) {
            throw new IntentException("No se identificó el tema de la nota");
        }
        String subject = optString(o, "subject");
        NoteMode mode = parseMode(optString(o, "mode"));

        String body;
        String doubts = null;
        if (mode == NoteMode.ELABORATED) {
            String[] parts = splitDoubts(gen.generateText(elaboratePrompt(topic.strip(), subject)));
            body = parts[0];
            doubts = parts[1];
        } else {
            body = gen.generateText(dictatedPrompt(userText)).strip();
        }
        if (body == null || body.isBlank()) {
            throw new IntentException("No pude generar el contenido de la nota; prueba a reformular");
        }
        return new NoteIntent(topic.strip(), subject, body, mode, doubts, confidence(o));
    }

    private static String dictatedPrompt(String userText) {
        return """
                Reorganiza y limpia estos apuntes en Markdown claro y conciso, en español. NO
                inventes ni añadas información que no esté; NO quites información. No pongas un
                título de nivel 1 ni un encabezado "Apuntes"; empieza por el contenido. Devuelve
                SOLO los apuntes.

                Apuntes:
                %s
                """.formatted(userText.strip());
    }

    private static String elaboratePrompt(String topic, String subject) {
        String ctx = (subject != null && !subject.isBlank()) ? topic + " (asignatura: " + subject + ")" : topic;
        return """
                Redacta unos apuntes de estudio claros y concisos en Markdown, en español, sobre:
                "%s". Usa listas y, si ayuda, una tabla breve. No pongas un título de nivel 1 ni
                un encabezado "Apuntes"; empieza por el contenido.

                Al final, añade una línea que empiece EXACTAMENTE por "DUDAS:" y enumera 1-3 cosas
                que el estudiante debería verificar o que podrían no ser exactas. Devuelve SOLO eso,
                sin preámbulos.
                """.formatted(ctx);
    }

    /** Separa el cuerpo de los apuntes de la sección de dudas ("DUDAS:" / "**Dudas:**"…). */
    private static String[] splitDoubts(String generated) {
        String text = generated == null ? "" : generated.strip();
        Matcher m = Pattern.compile("(?im)^[ \\t#*_>\\-]*dudas\\s*:?\\s*(.*)$").matcher(text);
        if (m.find()) {
            String body = text.substring(0, m.start()).strip();
            // Resto de la línea "DUDAS:" tras quitar énfasis Markdown sobrante (p. ej. "**").
            String inline = (m.group(1) == null ? "" : m.group(1))
                    .replaceAll("^[*_#\\s]+", "").replaceAll("[*_#\\s]+$", "");
            String after = text.substring(m.end()).strip();
            String doubts = (inline + "\n" + after).strip();
            return new String[]{body, doubts.isBlank() ? null : doubts};
        }
        return new String[]{text, null};
    }

    private EventIntent toEvent(JsonObject o, String userText) throws IntentException {
        String title = optString(o, "title");
        if (title == null || title.isBlank()) {
            throw new IntentException("No se identificó el título del evento");
        }
        Anchor anchor = combineDate(userText, parseDate(optString(o, "start")));
        if (anchor == null) {
            throw new IntentException("No se identificó la fecha del evento");
        }
        Parsed endParsed = parseDate(optString(o, "end"));
        LocalDateTime end = endParsed != null ? endParsed.dateTime() : null;
        return new EventIntent(title.strip(), optString(o, "subject"),
                anchor.dateTime(), end, !anchor.hasTime(), confidence(o));
    }

    private SessionIntent toSession(JsonObject o, String userText) throws IntentException {
        Anchor anchor = combineDate(userText, parseDate(optString(o, "start")));
        if (anchor == null) {
            throw new IntentException("No se identificó la hora de inicio de la sesión");
        }
        return new SessionIntent(optString(o, "subject"), optString(o, "topic"),
                anchor.dateTime(), optInt(o, "planned_min"), confidence(o));
    }

    /**
     * Combina la fecha del resolutor determinista (PRIORITARIA, arregla el bug de fechas del LLM)
     * con la del LLM: usa la fecha del resolutor y, para la hora, la del resolutor si la trae, si
     * no la del LLM, si no ninguna (día completo). Si el resolutor no detecta nada, cae a la del
     * LLM. Si ninguno da fecha, devuelve null (→ repregunta humana).
     */
    private Anchor combineDate(String userText, Parsed llm) {
        Optional<ResolvedDate> det = SpanishDateResolver.resolve(userText, LocalDate.now(zone));
        if (det.isPresent()) {
            ResolvedDate r = det.get();
            if (r.hasTime()) {
                return new Anchor(r.dateTime(), true);
            }
            LocalDate date = r.dateTime().toLocalDate();
            if (llm != null && llm.hasTime()) {
                return new Anchor(date.atTime(llm.dateTime().toLocalTime()), true);
            }
            return new Anchor(date.atStartOfDay(), false);
        }
        return llm != null ? new Anchor(llm.dateTime(), llm.hasTime()) : null;
    }

    private record Anchor(LocalDateTime dateTime, boolean hasTime) {
    }

    private static NoteMode parseMode(String raw) {
        if (raw != null && raw.trim().toLowerCase(Locale.ROOT).startsWith("elabor")) {
            return NoteMode.ELABORATED;
        }
        return NoteMode.DICTATED;
    }

    private static double confidence(JsonObject o) {
        return o.has("confidence") && o.get("confidence").isJsonPrimitive()
                ? clamp(o.get("confidence").getAsDouble()) : 0.0;
    }

    private static int optInt(JsonObject o, String key) {
        if (!o.has(key) || o.get(key).isJsonNull()) {
            return 0;
        }
        try {
            return o.get(key).getAsInt();
        } catch (Exception e) {
            return 0;
        }
    }

    /** Fecha parseada del modelo, con marca de si traía hora (si no, es de día completo). */
    private record Parsed(LocalDateTime dateTime, boolean hasTime) {
    }

    /** Parsea "YYYY-MM-DDTHH:MM" (con hora) o "YYYY-MM-DD" (día completo → 00:00). */
    private static Parsed parseDate(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String s = raw.trim();
        try {
            if (s.length() > 10) {
                return new Parsed(LocalDateTime.parse(s.substring(0, 16), LLM_DATE_TIME), true);
            }
            return new Parsed(LocalDate.parse(s, LLM_DATE).atStartOfDay(), false);
        } catch (Exception e) {
            return null;
        }
    }

    private static String optString(JsonObject o, String key) {
        if (!o.has(key) || o.get(key).isJsonNull()) {
            return null;
        }
        String v = o.get(key).getAsString();
        return "null".equalsIgnoreCase(v) ? null : v;
    }

    private static double clamp(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }
}
