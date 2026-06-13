package com.passport.bot;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * Decodifica audio no confiable (OGG/Opus de las notas de voz de Telegram) a PCM mono
 * s16le @ 16 kHz, que es lo que consume {@link VoskTranscriber}.
 *
 * <p>Es la ÚNICA pieza específica de plataforma del STT: aquí en el escritorio se delega
 * en ffmpeg; en Android (Fase 6) se sustituirá por una implementación con {@code MediaCodec}
 * sin tocar ni el {@code Transcriber} ni el frontend.
 *
 * <p>Seguridad (modo contingencia): el binario externo se invoca con una <b>lista de
 * argumentos fija</b> ({@link ProcessBuilder}, nunca un shell ni interpolación de texto del
 * usuario); el único argumento dinámico es una ruta de fichero temporal que generamos
 * nosotros. Se imponen topes duros de duración ({@code -t}) y de bytes leídos, y se mata el
 * proceso si se cuelga.
 */
public final class AudioDecoder {

    private static final int SAMPLE_RATE = 16_000;
    private static final int BYTES_PER_SAMPLE = 2; // s16le
    private static final int PROCESS_TIMEOUT_SECONDS = 60;

    private final String ffmpegPath;
    private final int maxSeconds;
    private final long maxPcmBytes;

    public AudioDecoder(String ffmpegPath, int maxSeconds, long maxAudioBytes) {
        this.ffmpegPath = Objects.requireNonNull(ffmpegPath, "ffmpegPath");
        this.maxSeconds = maxSeconds;
        // Tope defensivo del PCM de salida: duración máx × tasa × bytes/muestra + holgura.
        this.maxPcmBytes = (long) maxSeconds * SAMPLE_RATE * BYTES_PER_SAMPLE + 1024;
    }

    /**
     * @param inputAudio ruta a un fichero temporal CONTROLADO por nosotros (no texto del usuario).
     * @return PCM mono s16le @ 16 kHz.
     * @throws IOException si ffmpeg falla, se cuelga o el audio excede los topes.
     */
    public byte[] toPcm16(Path inputAudio) throws IOException, InterruptedException {
        Objects.requireNonNull(inputAudio, "inputAudio");
        List<String> cmd = List.of(
                ffmpegPath,
                "-hide_banner", "-loglevel", "error", "-nostdin",
                "-i", inputAudio.toAbsolutePath().toString(),
                "-ac", "1",                          // mono
                "-ar", String.valueOf(SAMPLE_RATE),  // 16 kHz
                "-f", "s16le",                       // PCM crudo 16-bit little-endian
                "-t", String.valueOf(maxSeconds),    // recorte duro de duración (defensa en profundidad)
                "pipe:1");                           // PCM a stdout (no deja nada en disco)

        Process p = new ProcessBuilder(cmd).start();
        Thread errDrain = drain(p.getErrorStream()); // evita deadlock si ffmpeg escribe en stderr
        byte[] pcm;
        try (InputStream out = p.getInputStream()) {
            pcm = readBounded(out, maxPcmBytes);
        } catch (IOException e) {
            p.destroyForcibly();
            throw e;
        }

        if (!p.waitFor(PROCESS_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            throw new IOException("ffmpeg excedió el tiempo límite");
        }
        errDrain.join(1000);
        if (p.exitValue() != 0) {
            throw new IOException("ffmpeg no pudo decodificar el audio (código " + p.exitValue() + ")");
        }
        if (pcm.length == 0) {
            throw new IOException("ffmpeg no produjo audio");
        }
        return pcm;
    }

    /** {@code true} si el binario de ffmpeg responde a {@code -version}. */
    public static boolean isAvailable(String ffmpegPath) {
        if (ffmpegPath == null || ffmpegPath.isBlank()) {
            return false;
        }
        try {
            Process p = new ProcessBuilder(ffmpegPath, "-version").redirectErrorStream(true).start();
            drain(p.getInputStream());
            return p.waitFor(10, TimeUnit.SECONDS) && p.exitValue() == 0;
        } catch (IOException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /** Lee hasta {@code maxBytes}; aborta si se excede (audio malicioso o demasiado grande). */
    private static byte[] readBounded(InputStream in, long maxBytes) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        long total = 0;
        int n;
        while ((n = in.read(chunk)) != -1) {
            total += n;
            if (total > maxBytes) {
                throw new IOException("el audio decodificado excede el límite (" + maxBytes + " bytes)");
            }
            buf.write(chunk, 0, n);
        }
        return buf.toByteArray();
    }

    /** Drena un stream en un hilo daemon para que el subproceso no se bloquee por pipes llenos. */
    private static Thread drain(InputStream in) {
        Thread t = new Thread(() -> {
            try (in) {
                in.readAllBytes();
            } catch (IOException ignored) {
                // el subproceso ya terminó; nada que hacer
            }
        });
        t.setDaemon(true);
        t.start();
        return t;
    }
}
