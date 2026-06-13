package com.passport.bot;

import com.passport.core.intent.IntentException;
import com.passport.core.intent.IntentExtractor;
import com.passport.core.model.EventIntent;
import com.passport.core.model.Intent;
import com.passport.core.model.NoteIntent;
import com.passport.core.model.SessionIntent;
import com.passport.core.model.TaskIntent;
import com.passport.core.repo.GitGateway;
import com.passport.core.stt.Transcriber;
import com.passport.core.service.EventResult;
import com.passport.core.service.NoteResult;
import com.passport.core.service.Outcome;
import com.passport.core.service.PassportService;
import com.passport.core.service.SessionResult;
import com.passport.core.service.TaskResult;
import org.telegram.telegrambots.client.okhttp.OkHttpTelegramClient;
import org.telegram.telegrambots.longpolling.util.LongPollingSingleThreadUpdateConsumer;
import org.telegram.telegrambots.meta.api.methods.AnswerCallbackQuery;
import org.telegram.telegrambots.meta.api.methods.GetFile;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.CallbackQuery;
import org.telegram.telegrambots.meta.api.objects.File;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.Voice;
import org.telegram.telegrambots.meta.api.objects.message.Message;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardRow;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.meta.generics.TelegramClient;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Frontend del bot (Fase 1). Recibe texto, extrae la intención con Gemma, pide
 * CONFIRMACIÓN humana (§8.3) y solo entonces escribe y sube al repo.
 *
 * <p>Es un consumidor de un solo hilo: los updates se procesan en serie, así que las
 * operaciones git quedan serializadas sin condiciones de carrera.
 */
public final class TelegramFrontend implements LongPollingSingleThreadUpdateConsumer {

    private static final DateTimeFormatter HUMAN = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final DateTimeFormatter HUMAN_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final String CONFIRM = "confirm";
    private static final String CANCEL = "cancel";

    private final Config cfg;
    private final Authorization auth;
    private final IntentExtractor extractor;
    private final PassportService service;
    private final TelegramClient client;
    /** Transcriptor de notas de voz; {@code null} si el STT está desactivado. */
    private final Transcriber transcriber;
    private final AudioDecoder decoder;

    /** Intenciones pendientes de confirmación, por chat. */
    private final Map<Long, Intent> pending = new ConcurrentHashMap<>();

    public TelegramFrontend(Config cfg, IntentExtractor extractor, GitGateway git, Transcriber transcriber) {
        this.cfg = cfg;
        this.auth = new Authorization(cfg.allowedChatIds);
        this.extractor = extractor;
        this.service = new PassportService(git, cfg.userZone);
        this.client = new OkHttpTelegramClient(cfg.botToken);
        this.transcriber = transcriber;
        this.decoder = new AudioDecoder(cfg.ffmpegPath, cfg.maxVoiceSeconds, cfg.maxVoiceBytes);
    }

    @Override
    public void consume(Update update) {
        try {
            if (update.hasCallbackQuery()) {
                onCallback(update.getCallbackQuery());
            } else if (update.hasMessage() && update.getMessage().hasText()) {
                onText(update.getMessage());
            } else if (update.hasMessage() && update.getMessage().hasVoice()) {
                onVoice(update.getMessage());
            }
        } catch (Exception e) {
            // No filtrar detalles internos al usuario (§8: errores sin stack traces).
            System.err.println("Error procesando update: " + e.getMessage());
        }
    }

    private void onText(Message message) {
        long chatId = message.getChatId();
        if (!auth.isAllowed(chatId)) {
            // Allowlist: ignorar en silencio a quien no está autorizado.
            return;
        }
        String text = message.getText().strip();
        if (text.equals("/start") || text.equals("/help")) {
            send(chatId, "Hola. Puedo crear esto en PASS a partir de lo que me escribas:\n"
                    + "• Tarea: \"Entregar la práctica 3 de Cálculo el viernes que viene\".\n"
                    + "• Evento: \"Tengo clase de Cálculo el lunes a las 10\".\n"
                    + "• Sesión: \"Planifica una sesión de estudio de Historia mañana a las 5\".\n"
                    + "• Nota: \"Apunta para Cálculo: la integral por partes es ∫u dv = uv − ∫v du\".\n"
                    + "Te pediré confirmación antes de guardar.");
            return;
        }

        handleUserText(chatId, text);
    }

    /** Tramo común: texto (escrito o transcrito de voz) → intención → confirmación humana. */
    private void handleUserText(long chatId, String text) {
        Intent intent;
        try {
            intent = extractor.extract(text);
        } catch (IntentException e) {
            send(chatId, "No lo he entendido: " + e.getMessage() + "\nPrueba a reformularlo.");
            return;
        }

        if (intent.confidence() < cfg.confidenceThreshold) {
            send(chatId, "No estoy seguro de haberlo entendido bien. ¿Puedes reformularlo más claro?");
            return;
        }
        // Solo las tareas exigen asignatura (§6.2); las notas pueden no llevarla.
        if (intent instanceof TaskIntent task && !task.hasSubject()) {
            send(chatId, "¿De qué asignatura es la tarea? Inclúyela en el mensaje, por favor.");
            return;
        }

        pending.put(chatId, intent);
        send(chatId, confirmationText(intent), confirmKeyboard());
    }

    /**
     * Nota de voz: descarga el audio, lo transcribe en local con Vosk y mete el texto en el
     * MISMO pipeline que el texto escrito. El audio es no confiable: se acota y se borra tras
     * transcribir (§8.6), y se muestra la transcripción para que el usuario la revise.
     */
    private void onVoice(Message message) {
        long chatId = message.getChatId();
        if (!auth.isAllowed(chatId)) {
            // Allowlist: la voz pasa por el MISMO control que el texto (§8.1), nunca se salta.
            return;
        }
        if (transcriber == null) {
            send(chatId, "Las notas de voz no están activadas. Escríbeme el texto y lo proceso igual.");
            return;
        }
        Voice voice = message.getVoice();
        // Topes con los metadatos ANTES de descargar nada.
        if (voice.getDuration() != null && voice.getDuration() > cfg.maxVoiceSeconds) {
            send(chatId, "El audio es muy largo (máximo " + cfg.maxVoiceSeconds + " s). Prueba a acortarlo.");
            return;
        }
        if (voice.getFileSize() != null && voice.getFileSize() > cfg.maxVoiceBytes) {
            send(chatId, "El audio es muy grande.");
            return;
        }

        send(chatId, "Transcribiendo tu nota de voz…");
        String text;
        try {
            byte[] pcm = downloadAndDecode(voice);
            text = transcriber.transcribe(pcm);
        } catch (Exception e) {
            // Sin detalles internos al usuario (§8: errores sin stack traces).
            System.err.println("Fallo STT: " + e.getMessage());
            send(chatId, "No he podido transcribir el audio. Prueba a escribirlo o a repetirlo más claro.");
            return;
        }
        if (text == null || text.isBlank()) {
            send(chatId, "No he entendido nada en el audio. ¿Puedes repetirlo más claro?");
            return;
        }
        send(chatId, "He entendido: «" + text + "»");
        handleUserText(chatId, text);
    }

    /**
     * Descarga el audio de Telegram a un temporal CONTROLADO por nosotros y lo decodifica a
     * PCM. Borra el temporal pase lo que pase (§8.6).
     */
    private byte[] downloadAndDecode(Voice voice) throws Exception {
        File tgFile = client.execute(GetFile.builder().fileId(voice.getFileId()).build());
        if (tgFile.getFileSize() != null && tgFile.getFileSize() > cfg.maxVoiceBytes) {
            throw new IOException("audio demasiado grande");
        }
        Path tmp = Files.createTempFile("passport-voice-", ".oga");
        try (InputStream in = client.downloadFileAsStream(tgFile)) {
            copyBounded(in, tmp, cfg.maxVoiceBytes);
            return decoder.toPcm16(tmp);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    /** Copia acotada: corta si excede el tope aunque los metadatos de Telegram mientan. */
    private static void copyBounded(InputStream in, Path dest, long maxBytes) throws IOException {
        try (OutputStream out = Files.newOutputStream(dest)) {
            byte[] chunk = new byte[8192];
            long total = 0;
            int n;
            while ((n = in.read(chunk)) != -1) {
                total += n;
                if (total > maxBytes) {
                    throw new IOException("el audio excede el límite (" + maxBytes + " bytes)");
                }
                out.write(chunk, 0, n);
            }
        }
    }

    private void onCallback(CallbackQuery query) {
        long chatId = query.getMessage().getChatId();
        ack(query.getId());
        if (!auth.isAllowed(chatId)) {
            return;
        }
        Intent intent = pending.remove(chatId);
        if (intent == null) {
            send(chatId, "No hay nada pendiente de confirmar.");
            return;
        }
        if (CANCEL.equals(query.getData())) {
            send(chatId, "Cancelado. No he escrito nada.");
            return;
        }
        if (!CONFIRM.equals(query.getData())) {
            return;
        }
        try {
            Outcome outcome = service.apply(intent);
            send(chatId, resultText(outcome));
        } catch (Exception e) {
            send(chatId, "No he podido guardarlo: " + e.getMessage());
        }
    }

    private String confirmationText(Intent intent) {
        if (intent instanceof TaskIntent task) {
            return "Voy a crear esta TAREA:\n\n"
                    + "• Tarea: " + task.title() + "\n"
                    + "• Asignatura: " + task.subjectName() + "\n"
                    + "• Entrega: " + HUMAN.format(task.dueLocal()) + "\n\n"
                    + "¿Lo confirmas?";
        }
        if (intent instanceof NoteIntent note) {
            String header = note.aiGenerated()
                    ? "Voy a crear esta NOTA (redactada por IA — revísala bien):"
                    : "Voy a crear esta NOTA:";
            return header + "\n\n"
                    + "• Tema: " + note.topic() + "\n"
                    + "• Asignatura: " + (note.hasSubject() ? note.subjectName() : "(ninguna)") + "\n"
                    + "• Apuntes:\n" + preview(note.body()) + "\n\n"
                    + "¿Lo confirmas?";
        }
        if (intent instanceof EventIntent event) {
            String cuando = event.allDay()
                    ? HUMAN_DATE.format(event.startLocal()) + " (todo el día)"
                    : HUMAN.format(event.startLocal())
                            + (event.endLocal() != null ? " – " + HUMAN.format(event.endLocal()) : "");
            return "Voy a crear este EVENTO:\n\n"
                    + "• Evento: " + event.title() + "\n"
                    + "• Asignatura: " + (event.hasSubject() ? event.subjectName() : "(ninguna)") + "\n"
                    + "• Cuándo: " + cuando + "\n\n"
                    + "¿Lo confirmas?";
        }
        if (intent instanceof SessionIntent session) {
            String duracion = session.plannedMin() > 0 ? session.plannedMin() + " min" : "50 min (por defecto)";
            String tema = (session.topic() != null && !session.topic().isBlank()) ? session.topic() : "(libre)";
            return "Voy a crear esta SESIÓN de estudio:\n\n"
                    + "• Asignatura: " + (session.hasSubject() ? session.subjectName() : "(ninguna)") + "\n"
                    + "• Tema: " + tema + "\n"
                    + "• Inicio: " + HUMAN.format(session.startLocal()) + "\n"
                    + "• Duración: " + duracion + "\n\n"
                    + "¿Lo confirmas?";
        }
        return "¿Lo confirmas?";
    }

    private String resultText(Outcome outcome) {
        if (outcome instanceof TaskResult r) {
            StringBuilder sb = new StringBuilder();
            sb.append("Hecho. He subido la tarea al repo:\n")
                    .append("• ").append(r.title()).append("\n")
                    .append("• Entrega (UTC): ").append(r.dueUtc()).append("\n");
            if (r.subjectCreated()) {
                sb.append("• Asignatura nueva creada: ").append(r.subjectName()).append("\n");
            }
            sb.append("\nAparecerá en PASS en su próxima sincronización.");
            return sb.toString();
        }
        if (outcome instanceof NoteResult r) {
            return "Hecho. He subido la nota al repo:\n"
                    + "• " + r.relativePath() + "\n\n"
                    + "Aparecerá en PASS (y en tu vault de Obsidian) en la próxima sincronización.";
        }
        if (outcome instanceof EventResult r) {
            StringBuilder sb = new StringBuilder();
            sb.append("Hecho. He subido el evento al repo:\n")
                    .append("• ").append(r.title()).append("\n")
                    .append("• Inicio (UTC): ").append(r.startUtc()).append("\n");
            if (r.subjectCreated()) {
                sb.append("• Asignatura nueva creada: ").append(r.subjectName()).append("\n");
            }
            sb.append("\nAparecerá en el Calendario de PASS en la próxima sincronización.");
            return sb.toString();
        }
        if (outcome instanceof SessionResult r) {
            StringBuilder sb = new StringBuilder();
            sb.append("Hecho. He planificado la sesión (sesión + evento de calendario):\n")
                    .append("• Inicio (UTC): ").append(r.startUtc()).append("\n")
                    .append("• Duración: ").append(r.plannedMin()).append(" min\n");
            if (r.subjectCreated()) {
                sb.append("• Asignatura nueva creada: ").append(r.subjectName()).append("\n");
            }
            sb.append("\nAparecerá en PASS (estudio y calendario) en la próxima sincronización.");
            return sb.toString();
        }
        return "Hecho.";
    }

    /** Recorta el cuerpo para la vista previa de confirmación. */
    private static String preview(String body) {
        String clean = body.strip();
        return clean.length() > 280 ? clean.substring(0, 280).strip() + "…" : clean;
    }

    private static InlineKeyboardMarkup confirmKeyboard() {
        InlineKeyboardButton ok = InlineKeyboardButton.builder().text("✅ Confirmar").callbackData(CONFIRM).build();
        InlineKeyboardButton no = InlineKeyboardButton.builder().text("✖️ Cancelar").callbackData(CANCEL).build();
        return InlineKeyboardMarkup.builder().keyboardRow(new InlineKeyboardRow(ok, no)).build();
    }

    private void send(long chatId, String text) {
        send(chatId, text, null);
    }

    private void send(long chatId, String text, InlineKeyboardMarkup markup) {
        SendMessage.SendMessageBuilder<?, ?> b = SendMessage.builder().chatId(chatId).text(text);
        if (markup != null) {
            b.replyMarkup(markup);
        }
        try {
            client.execute(b.build());
        } catch (TelegramApiException e) {
            System.err.println("No se pudo enviar mensaje a " + chatId + ": " + e.getMessage());
        }
    }

    private void ack(String callbackQueryId) {
        try {
            client.execute(AnswerCallbackQuery.builder().callbackQueryId(callbackQueryId).build());
        } catch (TelegramApiException e) {
            System.err.println("No se pudo responder al callback: " + e.getMessage());
        }
    }
}
