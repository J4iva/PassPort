package com.passport.bot;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.passport.core.stt.Transcriber;
import com.passport.core.stt.TranscriptionException;
import org.vosk.LibVosk;
import org.vosk.LogLevel;
import org.vosk.Model;
import org.vosk.Recognizer;

/**
 * Transcriptor on-device con Vosk (Kaldi), corriendo en el backend del bot.
 *
 * <p>El mismo motor (misma API {@link Model}/{@link Recognizer}) se reutiliza on-device
 * en Android (vosk-android) en la Fase 6; aquí solo cambia de dónde sale el PCM.
 *
 * <p>El {@link Model} es pesado (lee toda la carpeta del modelo y reserva memoria
 * nativa): se carga UNA vez en el constructor y se reutiliza durante toda la vida del
 * proceso. Cada transcripción usa un {@link Recognizer} nuevo (barato, estado limpio).
 */
public final class VoskTranscriber implements Transcriber, AutoCloseable {

    /** El modelo español es de 16 kHz; debe coincidir con el PCM que entrega el decoder. */
    private static final float SAMPLE_RATE = 16_000f;

    private final Model model;

    public VoskTranscriber(String modelPath) {
        LibVosk.setLogLevel(LogLevel.WARNINGS); // silenciar el log nativo verboso
        try {
            this.model = new Model(modelPath);
        } catch (Exception e) {
            // Sin stack trace al usuario; el detalle queda en la excepción para el log de arranque.
            throw new IllegalStateException("No se pudo cargar el modelo Vosk en: " + modelPath, e);
        }
    }

    @Override
    public String transcribe(byte[] pcm16) throws TranscriptionException {
        if (pcm16 == null || pcm16.length == 0) {
            throw new TranscriptionException("Audio vacío");
        }
        try (Recognizer rec = new Recognizer(model, SAMPLE_RATE)) {
            rec.acceptWaveForm(pcm16, pcm16.length); // audio corto: se alimenta de una vez
            JsonObject res = JsonParser.parseString(rec.getFinalResult()).getAsJsonObject();
            return res.has("text") ? res.get("text").getAsString().strip() : "";
        } catch (Exception e) {
            throw new TranscriptionException("Fallo al transcribir con Vosk", e);
        }
    }

    @Override
    public void close() {
        model.close(); // libera la memoria nativa del modelo al apagar
    }
}
