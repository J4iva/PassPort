package com.passport.bot;

import com.passport.bot.auth.DpapiTokenStore;
import com.passport.bot.auth.GitHubAuthenticator;
import com.passport.bot.auth.GitHubDeviceAuth;
import com.passport.core.intent.IntentExtractor;
import com.passport.core.intent.LlmIntentExtractor;
import com.passport.core.repo.GitGateway;
import com.passport.core.stt.Transcriber;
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

        IntentExtractor extractor = new LlmIntentExtractor(
                new OllamaTextGenerator(cfg.ollamaUrl, cfg.ollamaModel), cfg.userZone);
        GitGateway git = new JGitGateway(cfg, githubToken);
        Transcriber transcriber = buildTranscriber(cfg);
        TelegramFrontend bot = new TelegramFrontend(cfg, extractor, git, transcriber);

        try (TelegramBotsLongPollingApplication app = new TelegramBotsLongPollingApplication()) {
            app.registerBot(cfg.botToken, bot);
            System.out.println("PassPort en marcha. Allowlist: " + cfg.allowedChatIds.size()
                    + " chat(s). Esperando mensajes… (Ctrl+C para salir)");
            Thread.currentThread().join();
        } finally {
            if (transcriber instanceof AutoCloseable c) {
                try {
                    c.close(); // libera la memoria nativa del modelo Vosk
                } catch (Exception ignored) {
                    // apagando; nada que hacer
                }
            }
        }
    }

    /**
     * Construye el transcriptor de voz (Fase 5) si está configurado y ffmpeg está disponible.
     * Si falta cualquiera de los dos, devuelve {@code null} y el bot sigue sirviendo texto.
     */
    private static Transcriber buildTranscriber(Config cfg) {
        if (!cfg.sttEnabled()) {
            System.out.println("STT desactivado (sin VOSK_MODEL_PATH): solo proceso texto.");
            return null;
        }
        if (!AudioDecoder.isAvailable(cfg.ffmpegPath)) {
            System.out.println("Aviso: VOSK_MODEL_PATH definido pero ffmpeg no está disponible ("
                    + cfg.ffmpegPath + "); STT desactivado.");
            return null;
        }
        Transcriber stt = new VoskTranscriber(cfg.voskModelPath);
        System.out.println("STT activado (Vosk): " + cfg.voskModelPath);
        return stt;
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
