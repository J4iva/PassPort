package com.passport.bot;

import com.passport.bot.auth.DpapiTokenStore;
import com.passport.bot.auth.GitHubAuthenticator;
import com.passport.bot.auth.GitHubDeviceAuth;
import com.passport.core.intent.IntentExtractor;
import com.passport.core.repo.GitGateway;
import org.telegram.telegrambots.longpolling.TelegramBotsLongPollingApplication;

/**
 * Punto de entrada del bot de Fase 1. Lee la configuración del entorno (secretos
 * fuera del código, §8.5), resuelve la autenticación de GitHub (Device Flow o PAT),
 * arranca el long-polling y se queda escuchando.
 */
public final class Main {

    /** Scope OAuth: acceso de lectura/escritura a repos (incluye privados). */
    private static final String GITHUB_SCOPE = "repo";

    private Main() {
    }

    public static void main(String[] args) throws Exception {
        Config cfg = Config.fromEnv();

        String githubToken = resolveGithubToken(cfg);

        IntentExtractor extractor =
                new OllamaIntentExtractor(cfg.ollamaUrl, cfg.ollamaModel, cfg.userZone);
        GitGateway git = new JGitGateway(cfg, githubToken);
        TelegramFrontend bot = new TelegramFrontend(cfg, extractor, git);

        try (TelegramBotsLongPollingApplication app = new TelegramBotsLongPollingApplication()) {
            app.registerBot(cfg.botToken, bot);
            System.out.println("PassPort en marcha. Allowlist: " + cfg.allowedChatIds.size()
                    + " chat(s). Esperando mensajes… (Ctrl+C para salir)");
            Thread.currentThread().join();
        }
    }

    /** Usa el PAT si está configurado; si no, ejecuta el Device Flow de GitHub. */
    private static String resolveGithubToken(Config cfg) throws Exception {
        if (cfg.hasPat()) {
            System.out.println("Usando PAT de GitHub (Device Flow omitido).");
            return cfg.githubPat;
        }
        GitHubAuthenticator auth = new GitHubAuthenticator(
                DpapiTokenStore.forCurrentOs(),
                new GitHubDeviceAuth(cfg.githubClientId, GITHUB_SCOPE));

        return auth.ensureToken(code -> {
            System.out.println();
            System.out.println("=== Autoriza PassPort en GitHub ===");
            System.out.println("1) Abre en el navegador: " + code.verificationUri());
            System.out.println("2) Introduce este código:  " + code.userCode());
            System.out.println("Esperando tu autorización…");
            System.out.println();
        });
    }
}
