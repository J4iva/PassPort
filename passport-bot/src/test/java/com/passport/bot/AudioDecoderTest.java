package com.passport.bot;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Tests del decodificador de audio. Los que necesitan ffmpeg se saltan si no está instalado
 * (assumeTrue), para no romper el build en máquinas sin ffmpeg.
 */
class AudioDecoderTest {

    private static final String FFMPEG = "ffmpeg";
    /** 1 s de PCM mono s16le @ 16 kHz = 16000 muestras × 2 bytes = 32000 bytes. */
    private static final int BYTES_PER_SECOND = 16_000 * 2;

    @Test
    void decodificaAudioCortoAPcm(@TempDir Path dir) throws Exception {
        assumeTrue(AudioDecoder.isAvailable(FFMPEG), "ffmpeg no disponible");
        Path wav = dir.resolve("tono.wav");
        generaTono(wav, 1);

        byte[] pcm = new AudioDecoder(FFMPEG, 120, 10_485_760L).toPcm16(wav);

        // ~1 s de audio; margen amplio para no depender de redondeos de ffmpeg.
        assertTrue(pcm.length > BYTES_PER_SECOND / 2, "PCM demasiado corto: " + pcm.length);
        assertTrue(pcm.length < BYTES_PER_SECOND * 2L, "PCM demasiado largo: " + pcm.length);
    }

    @Test
    void recortaLaDuracionAlTope(@TempDir Path dir) throws Exception {
        assumeTrue(AudioDecoder.isAvailable(FFMPEG), "ffmpeg no disponible");
        Path wav = dir.resolve("largo.wav");
        generaTono(wav, 5); // 5 s de entrada...

        byte[] pcm = new AudioDecoder(FFMPEG, 1, 10_485_760L).toPcm16(wav); // ...pero tope de 1 s

        // El -t 1 de ffmpeg debe recortar: muy por debajo de los 5 s de entrada.
        assertTrue(pcm.length < BYTES_PER_SECOND * 3L, "no recortó la duración: " + pcm.length);
    }

    @Test
    void isAvailableFalseParaBinarioInexistente() {
        assertFalse(AudioDecoder.isAvailable("ffmpeg-que-no-existe-xyz"));
        assertFalse(AudioDecoder.isAvailable(""));
        assertFalse(AudioDecoder.isAvailable(null));
    }

    /** Genera un WAV de prueba con un tono senoidal usando el propio ffmpeg. */
    private static void generaTono(Path dest, int seconds) throws Exception {
        Process p = new ProcessBuilder(
                FFMPEG, "-hide_banner", "-loglevel", "error", "-y",
                "-f", "lavfi", "-i", "sine=frequency=440:duration=" + seconds,
                dest.toAbsolutePath().toString()).start();
        p.getInputStream().readAllBytes();
        p.getErrorStream().readAllBytes();
        if (!p.waitFor(30, TimeUnit.SECONDS) || p.exitValue() != 0) {
            throw new IllegalStateException("no se pudo generar el WAV de prueba");
        }
    }
}
