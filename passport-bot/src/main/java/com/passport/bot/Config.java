package com.passport.bot;

import java.nio.file.Path;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Configuración leída SOLO de variables de entorno (§8.5: los secretos viven en el
 * backend, nunca en el repo ni en el código). Falla rápido si falta algo crítico.
 */
public final class Config {

    public final String botToken;
    public final Set<Long> allowedChatIds;
    public final String syncRepoUrl;
    /** client_id de la OAuth App de GitHub para el Device Flow (público, no es secreto). */
    public final String githubClientId;
    /** PAT opcional: si está, se usa y se salta el Device Flow (escape hatch para power users). */
    public final String githubPat;
    public final String gitUserName;
    public final String gitUserEmail;
    public final Path workDir;
    public final String ollamaUrl;
    public final String ollamaModel;
    public final ZoneId userZone;
    public final double confidenceThreshold;
    /** Ruta a la carpeta del modelo Vosk. Vacío = STT (notas de voz) desactivado. */
    public final String voskModelPath;
    /** Tope de duración del audio de una nota de voz (segundos). */
    public final int maxVoiceSeconds;
    /** Tope de tamaño del audio crudo descargado (bytes). */
    public final long maxVoiceBytes;
    /** Binario de ffmpeg para decodificar el audio (por defecto, el del PATH). */
    public final String ffmpegPath;

    private Config(String botToken, Set<Long> allowedChatIds, String syncRepoUrl, String githubClientId,
                   String githubPat, String gitUserName, String gitUserEmail, Path workDir, String ollamaUrl,
                   String ollamaModel, ZoneId userZone, double confidenceThreshold,
                   String voskModelPath, int maxVoiceSeconds, long maxVoiceBytes, String ffmpegPath) {
        this.botToken = botToken;
        this.allowedChatIds = allowedChatIds;
        this.syncRepoUrl = syncRepoUrl;
        this.githubClientId = githubClientId;
        this.githubPat = githubPat;
        this.gitUserName = gitUserName;
        this.gitUserEmail = gitUserEmail;
        this.workDir = workDir;
        this.ollamaUrl = ollamaUrl;
        this.ollamaModel = ollamaModel;
        this.userZone = userZone;
        this.confidenceThreshold = confidenceThreshold;
        this.voskModelPath = voskModelPath;
        this.maxVoiceSeconds = maxVoiceSeconds;
        this.maxVoiceBytes = maxVoiceBytes;
        this.ffmpegPath = ffmpegPath;
    }

    /** {@code true} si hay PAT configurado (se usa en vez del Device Flow). */
    public boolean hasPat() {
        return githubPat != null && !githubPat.isBlank();
    }

    /** {@code true} si el STT (notas de voz) está configurado (hay modelo Vosk). */
    public boolean sttEnabled() {
        return voskModelPath != null && !voskModelPath.isBlank();
    }

    /**
     * Construye la configuración desde el entorno (con apoyo opcional de un fichero
     * {@code .env} para desarrollo), validando lo obligatorio.
     */
    public static Config fromEnv() {
        DotEnv env = DotEnv.load();

        String token = require(env, "BOT_TOKEN");
        Set<Long> ids = parseChatIds(require(env, "ALLOWED_CHAT_IDS"));
        if (ids.isEmpty()) {
            throw new IllegalStateException("ALLOWED_CHAT_IDS no puede estar vacío: un bot abierto es un riesgo de seguridad");
        }
        String repo = require(env, "SYNC_REPO_URL");

        // PAT opcional; si no hay, el client_id del Device Flow es obligatorio.
        String pat = optional(env, "GITHUB_PAT", "");
        boolean hasPat = !pat.isBlank();
        String clientId = hasPat ? optional(env, "GITHUB_CLIENT_ID", "") : require(env, "GITHUB_CLIENT_ID");

        String userName = optional(env, "GIT_AUTHOR_NAME", "PassPort");
        String userEmail = optional(env, "GIT_AUTHOR_EMAIL", "passport@local");
        Path work = Path.of(optional(env, "WORK_DIR", "sync-repo"));
        // 127.0.0.1 en vez de localhost: evita que Java intente IPv6 (::1) y falle,
        // ya que Ollama escucha por defecto solo en 127.0.0.1.
        String ollamaUrl = optional(env, "OLLAMA_URL", "http://127.0.0.1:11434");
        String ollamaModel = optional(env, "OLLAMA_MODEL", "gemma2:2b");
        ZoneId zone = ZoneId.of(optional(env, "USER_TIMEZONE", "Europe/Madrid"));
        double threshold = Double.parseDouble(optional(env, "CONFIDENCE_THRESHOLD", "0.6"));

        // STT (notas de voz, Fase 5). Opcional: sin VOSK_MODEL_PATH el bot funciona igual,
        // solo que las notas de voz quedan desactivadas.
        String voskModelPath = optional(env, "VOSK_MODEL_PATH", "");
        int maxVoiceSeconds = Integer.parseInt(optional(env, "MAX_VOICE_SECONDS", "120"));
        long maxVoiceBytes = Long.parseLong(optional(env, "MAX_VOICE_BYTES", "10485760")); // 10 MiB
        String ffmpegPath = optional(env, "FFMPEG_PATH", "ffmpeg");

        return new Config(token, ids, repo, clientId, hasPat ? pat.trim() : null, userName, userEmail, work,
                ollamaUrl, ollamaModel, zone, threshold, voskModelPath, maxVoiceSeconds, maxVoiceBytes, ffmpegPath);
    }

    private static Set<Long> parseChatIds(String raw) {
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(Long::parseLong)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private static String require(DotEnv env, String key) {
        String v = env.get(key);
        if (v == null || v.isBlank()) {
            throw new IllegalStateException("Falta la configuración obligatoria: " + key
                    + " (defínela como variable de entorno o en el fichero .env)");
        }
        return v.trim();
    }

    private static String optional(DotEnv env, String key, String def) {
        String v = env.get(key);
        return (v == null || v.isBlank()) ? def : v.trim();
    }
}
