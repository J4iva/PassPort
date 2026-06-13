package com.passport.bot;

import com.passport.core.intent.IntentExtractor;
import com.passport.core.repo.GitGateway;
import org.telegram.telegrambots.longpolling.TelegramBotsLongPollingApplication;

/**
 * Punto de entrada del bot de Fase 1. Lee la configuración del entorno (secretos
 * fuera del código, §8.5), arranca el long-polling y se queda escuchando.
 */
public final class Main {

    private Main() {
    }

    public static void main(String[] args) throws Exception {
        Config cfg = Config.fromEnv();
        IntentExtractor extractor =
                new OllamaIntentExtractor(cfg.ollamaUrl, cfg.ollamaModel, cfg.userZone);
        GitGateway git = new JGitGateway(cfg);
        TelegramFrontend bot = new TelegramFrontend(cfg, extractor, git);

        try (TelegramBotsLongPollingApplication app = new TelegramBotsLongPollingApplication()) {
            app.registerBot(cfg.botToken, bot);
            System.out.println("PassPort en marcha. Allowlist: " + cfg.allowedChatIds.size()
                    + " chat(s). Esperando mensajes… (Ctrl+C para salir)");
            Thread.currentThread().join();
        }
    }
}
