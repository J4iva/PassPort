package com.passport.core.stt;

/**
 * Convierte audio hablado en texto (speech-to-text), para alimentar el mismo pipeline
 * de intención que el texto escrito.
 *
 * <p>El contrato es deliberadamente portable: recibe PCM crudo en un formato canónico
 * ({@code mono, 16 bits con signo, little-endian, 16 kHz}) y devuelve texto. La
 * decodificación del formato concreto de cada plataforma (OGG/Opus en el bot de
 * Telegram, {@code MediaCodec} en Android) es responsabilidad del frontend, no de esta
 * interfaz. Así la implementación del motor (Vosk) se reutiliza tal cual on-device.
 *
 * <p>Seguridad: el audio de origen es <b>no confiable</b>. El frontend valida tamaño y
 * duración y lo borra tras transcribir; aquí solo entra PCM ya acotado.
 */
public interface Transcriber {

    /**
     * @param pcm16 audio en PCM mono s16le @ 16 kHz (no confiable, ya acotado por el frontend).
     * @return texto transcrito en español; puede ser cadena vacía si no se reconoció nada.
     * @throws TranscriptionException si el motor de STT falla.
     */
    String transcribe(byte[] pcm16) throws TranscriptionException;
}
