package com.passport.bot;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.passport.core.intent.IntentException;
import com.passport.core.intent.IntentExtractor;
import com.passport.core.model.EventIntent;
import com.passport.core.model.Intent;
import com.passport.core.model.NoteIntent;
import com.passport.core.model.NoteMode;
import com.passport.core.model.SessionIntent;
import com.passport.core.model.TaskIntent;
import com.passport.core.util.SpanishDateResolver;
import com.passport.core.util.SpanishDateResolver.ResolvedDate;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extrae la intención con un LLM pequeño (Gemma) servido por Ollama en local.
 *
 * <p>Seguridad (§8.2): el modelo SOLO devuelve campos de datos en JSON con esquema
 * estricto; jamás rutas, nombres de fichero ni UUID. Aquí parseamos y validamos esa
 * salida; el resto del núcleo construye los ficheros. Si el JSON no cuadra, fallamos
 * y pedimos reformular en vez de inventar.
 */
public final class OllamaIntentExtractor implements IntentExtractor {

    private static final Locale ES = Locale.forLanguageTag("es-ES");

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();
    private static final DateTimeFormatter LLM_DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm");
    private static final DateTimeFormatter LLM_DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final String ollamaUrl;
    private final String model;
    private final ZoneId zone;

    public OllamaIntentExtractor(String ollamaUrl, String model, ZoneId zone) {
        this.ollamaUrl = ollamaUrl.replaceAll("/+$", "");
        this.model = model;
        this.zone = zone;
    }

    @Override
    public Intent extract(String userText) throws IntentException {
        if (userText == null || userText.isBlank()) {
            throw new IntentException("Mensaje vacío");
        }
        String raw = callOllama(buildPrompt(userText));
        JsonObject obj = parseModelJson(raw);
        return toIntent(obj, userText);
    }

    private String buildPrompt(String userText) {
        LocalDate today = LocalDate.now(zone);
        String weekday = today.getDayOfWeek().getDisplayName(TextStyle.FULL, ES);
        // Prompt cerrado: clasifica en 1 de 4 tipos y devuelve SOLO un objeto JSON.
        return """
                Eres un asistente para una app de estudio. Clasifica el mensaje del usuario en UN
                tipo y devuelve SOLO un objeto JSON, sin texto adicional.

                Hoy es %s (%s), zona horaria del usuario: %s.

                Tipos:
                - "task": algo que hay que ENTREGAR o HACER para una fecha (deadline, entrega).
                - "event": algo que OCURRE a una hora (clase, reunión, examen, cita).
                - "session": una SESIÓN de estudio/pomodoro que se quiere PLANIFICAR (con duración).
                - "note": CONTENIDO para recordar o estudiar. En notas, elige el modo:
                    · mode="dictado": el usuario APORTA el contenido; tú solo lo limpias/organizas.
                    · mode="elaborar": el usuario PIDE que TÚ redactes/expliques el tema ("hazme
                      apuntes de…", "explícame X").

                Rellena cada campo con el valor REAL extraído del mensaje (no copies estas
                descripciones). Usa EXACTAMENTE las claves del esquema del tipo elegido:
                task:    {"type":"task","title":"...","subject":"... o null","due":"YYYY-MM-DDTHH:MM o YYYY-MM-DD","confidence":0-1}
                event:   {"type":"event","title":"...","subject":"... o null","start":"YYYY-MM-DDTHH:MM o YYYY-MM-DD","end":"YYYY-MM-DDTHH:MM o null","confidence":0-1}
                session: {"type":"session","subject":"... o null","topic":"... o null","start":"YYYY-MM-DDTHH:MM","planned_min":entero o null,"confidence":0-1}
                note:    {"type":"note","mode":"dictado|elaborar","topic":"tema corto","subject":"... o null","confidence":0-1}

                Mensaje del usuario:
                %s
                """.formatted(today, weekday, zone, userText.strip());
    }

    /** Llamada de extracción: salida JSON, temperatura baja (estable). */
    private String callOllama(String prompt) throws IntentException {
        return callOllama(prompt, true, 0.1);
    }

    /** Llamada de generación: texto libre (sin JSON), algo más de temperatura. */
    private String callOllamaText(String prompt) throws IntentException {
        return callOllama(prompt, false, 0.3);
    }

    private String callOllama(String prompt, boolean asJson, double temperature) throws IntentException {
        JsonObject body = new JsonObject();
        body.addProperty("model", model);
        body.addProperty("prompt", prompt);
        body.addProperty("stream", false);
        if (asJson) {
            body.addProperty("format", "json");
        }
        JsonObject options = new JsonObject();
        options.addProperty("temperature", temperature);
        body.add("options", options);

        HttpRequest req = HttpRequest.newBuilder(URI.create(ollamaUrl + "/api/generate"))
                .timeout(Duration.ofSeconds(60))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();
        try {
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) {
                throw new IntentException("Ollama respondió " + resp.statusCode());
            }
            JsonObject envelope = JsonParser.parseString(resp.body()).getAsJsonObject();
            if (!envelope.has("response")) {
                throw new IntentException("Respuesta de Ollama sin campo 'response'");
            }
            return envelope.get("response").getAsString();
        } catch (IntentException e) {
            throw e;
        } catch (Exception e) {
            throw new IntentException("No se pudo contactar con Ollama en " + ollamaUrl, e);
        }
    }

    private JsonObject parseModelJson(String modelOutput) throws IntentException {
        try {
            return JsonParser.parseString(modelOutput.trim()).getAsJsonObject();
        } catch (Exception e) {
            throw new IntentException("El modelo no devolvió JSON válido", e);
        }
    }

    private Intent toIntent(JsonObject o, String userText) throws IntentException {
        String type = optString(o, "type");
        if (type == null) {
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
     * Una nota se construye en DOS pasos: la 1ª llamada (JSON) ya clasificó tema/asignatura/
     * modo; aquí una 2ª llamada genera el CUERPO como texto plano (un LLM redacta mejor texto
     * libre que metiendo Markdown largo dentro de un campo JSON, donde un modelo pequeño copia
     * la descripción o rompe el escape).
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
            String[] parts = splitDoubts(callOllamaText(elaboratePrompt(topic.strip(), subject)));
            body = parts[0];
            doubts = parts[1];
        } else {
            body = callOllamaText(dictatedPrompt(userText)).strip();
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
     * Combina la fecha del resolutor determinista (PRIORITARIA, arregla el bug de fechas del
     * LLM) con la del LLM: usa la fecha del resolutor y, para la hora, la del resolutor si la
     * trae, si no la del LLM, si no ninguna (día completo). Si el resolutor no detecta nada,
     * cae a la fecha del LLM. Si ninguno da fecha, devuelve null (→ repregunta humana).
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
