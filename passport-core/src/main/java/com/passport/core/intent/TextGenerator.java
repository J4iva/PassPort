package com.passport.core.intent;

/**
 * Generador de texto de un LLM, agnóstico de plataforma. Lo implementa cada frontend: Ollama
 * (HTTP) en el bot de escritorio; Gemma-3n on-device (LiteRT-LM) en la app Android.
 *
 * <p>Permite que {@link LlmIntentExtractor} —la lógica de prompt, parseo y resolución de fechas,
 * que vive en el núcleo— se reutilice TAL CUAL entre plataformas: solo cambia esta costura.
 */
public interface TextGenerator {

    /** Genera salida orientada a JSON (esquema estricto, temperatura baja para estabilidad). */
    String generateJson(String prompt) throws IntentException;

    /** Genera texto libre (p. ej. el cuerpo de una nota redactada). */
    String generateText(String prompt) throws IntentException;
}
