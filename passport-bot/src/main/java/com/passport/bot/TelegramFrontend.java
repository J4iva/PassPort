package com.passport.bot;

import com.passport.core.intent.IntentException;
import com.passport.core.intent.IntentExtractor;
import com.passport.core.model.Intent;
import com.passport.core.repo.GitGateway;
import com.passport.core.service.TaskResult;
import com.passport.core.service.TaskWriter;
import org.telegram.telegrambots.client.okhttp.OkHttpTelegramClient;
import org.telegram.telegrambots.longpolling.util.LongPollingSingleThreadUpdateConsumer;
import org.telegram.telegrambots.meta.api.methods.AnswerCallbackQuery;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.CallbackQuery;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.message.Message;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardRow;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.meta.generics.TelegramClient;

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
    private static final String CONFIRM = "confirm";
    private static final String CANCEL = "cancel";

    private final Config cfg;
    private final Authorization auth;
    private final IntentExtractor extractor;
    private final TaskWriter taskWriter;
    private final TelegramClient client;

    /** Intenciones pendientes de confirmación, por chat. */
    private final Map<Long, Intent> pending = new ConcurrentHashMap<>();

    public TelegramFrontend(Config cfg, IntentExtractor extractor, GitGateway git) {
        this.cfg = cfg;
        this.auth = new Authorization(cfg.allowedChatIds);
        this.extractor = extractor;
        this.taskWriter = new TaskWriter(git, cfg.userZone);
        this.client = new OkHttpTelegramClient(cfg.botToken);
    }

    @Override
    public void consume(Update update) {
        try {
            if (update.hasCallbackQuery()) {
                onCallback(update.getCallbackQuery());
            } else if (update.hasMessage() && update.getMessage().hasText()) {
                onText(update.getMessage());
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
            send(chatId, "Hola. Escríbeme una tarea con su asignatura y fecha, p. ej.:\n"
                    + "\"Entregar la práctica 3 de Cálculo el viernes que viene\".");
            return;
        }

        Intent intent;
        try {
            intent = extractor.extract(text);
        } catch (IntentException e) {
            send(chatId, "No lo he entendido: " + e.getMessage() + "\nPrueba a reformularlo.");
            return;
        }

        if (intent.confidence() < cfg.confidenceThreshold) {
            send(chatId, "No estoy seguro de haberlo entendido bien. ¿Puedes reformularlo con la "
                    + "asignatura y la fecha más claras?");
            return;
        }
        if (!intent.hasSubject()) {
            send(chatId, "¿De qué asignatura es la tarea? Inclúyela en el mensaje, por favor.");
            return;
        }

        pending.put(chatId, intent);
        send(chatId, confirmationText(intent), confirmKeyboard());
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
            TaskResult r = taskWriter.createTask(intent);
            send(chatId, resultText(r));
        } catch (Exception e) {
            send(chatId, "No he podido crear la tarea: " + e.getMessage());
        }
    }

    private String confirmationText(Intent intent) {
        return "Voy a crear esta tarea:\n\n"
                + "• Tarea: " + intent.title() + "\n"
                + "• Asignatura: " + intent.subjectName() + "\n"
                + "• Entrega: " + HUMAN.format(intent.dueLocal()) + "\n\n"
                + "¿Lo confirmas?";
    }

    private String resultText(TaskResult r) {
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
