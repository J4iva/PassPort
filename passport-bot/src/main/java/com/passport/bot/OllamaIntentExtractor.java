package com.passport.bot;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.passport.core.intent.IntentException;
import com.passport.core.intent.IntentExtractor;
import com.passport.core.model.EventIntent;
import com.passport.core.model.Intent;
import com.passport.core.model.NoteIntent;
import com.passport.core.model.SessionIntent;
import com.passport.core.model.TaskIntent;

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
        return toIntent(obj);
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
                - "note": CONTENIDO para recordar o estudiar (apuntes, explicaciones, ideas).

                Usa EXACTAMENTE las claves del esquema del tipo elegido:
                task:    {"type":"task","title":"...","subject":"... o null","due":"YYYY-MM-DDTHH:MM o YYYY-MM-DD","confidence":0-1}
                event:   {"type":"event","title":"...","subject":"... o null","start":"YYYY-MM-DDTHH:MM o YYYY-MM-DD","end":"YYYY-MM-DDTHH:MM o null","confidence":0-1}
                session: {"type":"session","subject":"... o null","topic":"... o null","start":"YYYY-MM-DDTHH:MM","planned_min":entero o null,"confidence":0-1}
                note:    {"type":"note","topic":"...","subject":"... o null","body":"apuntes en Markdown; NO inventes ni omitas","confidence":0-1}

                Mensaje del usuario:
                %s
                """.formatted(today, weekday, zone, userText.strip());
    }

    private String callOllama(String prompt) throws IntentException {
        JsonObject body = new JsonObject();
        body.addProperty("model", model);
        body.addProperty("prompt", prompt);
        body.addProperty("stream", false);
        body.addProperty("format", "json");
        // Temperatura baja = salida más estable para extracción.
        JsonObject options = new JsonObject();
        options.addProperty("temperature", 0.1);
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

    private Intent toIntent(JsonObject o) throws IntentException {
        String type = optString(o, "type");
        if (type == null) {
            throw new IntentException("No pude clasificar el mensaje (falta el tipo)");
        }
        return switch (type.toLowerCase(Locale.ROOT)) {
            case "task" -> toTask(o);
            case "note" -> toNote(o);
            case "event" -> toEvent(o);
            case "session" -> toSession(o);
            default -> throw new IntentException("No pude clasificar el mensaje (tipo desconocido: " + type + ")");
        };
    }

    private TaskIntent toTask(JsonObject o) throws IntentException {
        String title = optString(o, "title");
        if (title == null || title.isBlank()) {
            throw new IntentException("No se identificó el título de la tarea");
        }
        String subject = optString(o, "subject");
        LocalDateTime due = DueParser.parse(optString(o, "due"));
        if (due == null) {
            throw new IntentException("No se identificó la fecha de entrega");
        }
        return new TaskIntent(title.strip(), subject, due, confidence(o));
    }

    private NoteIntent toNote(JsonObject o) throws IntentException {
        String topic = optString(o, "topic");
        if (topic == null || topic.isBlank()) {
            throw new IntentException("No se identificó el tema de la nota");
        }
        String body = optString(o, "body");
        if (body == null || body.isBlank()) {
            throw new IntentException("No se identificó el contenido de la nota");
        }
        String subject = optString(o, "subject");
        return new NoteIntent(topic.strip(), subject, body.strip(), confidence(o));
    }

    private EventIntent toEvent(JsonObject o) throws IntentException {
        String title = optString(o, "title");
        if (title == null || title.isBlank()) {
            throw new IntentException("No se identificó el título del evento");
        }
        Parsed start = parseDate(optString(o, "start"));
        if (start == null) {
            throw new IntentException("No se identificó la fecha del evento");
        }
        Parsed endParsed = parseDate(optString(o, "end"));
        LocalDateTime end = endParsed != null ? endParsed.dateTime() : null;
        boolean allDay = !start.hasTime();
        return new EventIntent(title.strip(), optString(o, "subject"), start.dateTime(), end, allDay, confidence(o));
    }

    private SessionIntent toSession(JsonObject o) throws IntentException {
        Parsed start = parseDate(optString(o, "start"));
        if (start == null) {
            throw new IntentException("No se identificó la hora de inicio de la sesión");
        }
        return new SessionIntent(optString(o, "subject"), optString(o, "topic"),
                start.dateTime(), optInt(o, "planned_min"), confidence(o));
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
                return new Parsed(LocalDateTime.parse(s.substring(0, 16), DueParser.DATE_TIME), true);
            }
            return new Parsed(LocalDate.parse(s, DueParser.DATE).atStartOfDay(), false);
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

    /** Interpreta la fecha que devuelve el modelo (con o sin hora). */
    static final class DueParser {
        private static final DateTimeFormatter DATE_TIME =
                DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm");
        private static final DateTimeFormatter DATE =
                DateTimeFormatter.ofPattern("yyyy-MM-dd");

        private DueParser() {
        }

        static LocalDateTime parse(String raw) {
            if (raw == null || raw.isBlank()) {
                return null;
            }
            String s = raw.trim();
            try {
                if (s.length() > 10) {
                    return LocalDateTime.parse(s.substring(0, 16), DATE_TIME);
                }
                // Solo fecha → la entrega vence al final del día (23:59 local).
                return LocalDate.parse(s, DATE).atTime(23, 59);
            } catch (Exception e) {
                return null;
            }
        }
    }
}
