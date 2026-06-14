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

    /**
     * Genera JSON forzándolo a un {@code jsonSchema} (constrained decoding) cuando la plataforma lo
     * soporta. El {@code prompt} describe la tarea; el {@code jsonSchema} (un JSON Schema del objeto
     * esperado) restringe la salida para que sea válida por construcción. Implementaciones sin
     * constrained decoding pueden ignorar el esquema: el contrato por defecto delega en
     * {@link #generateJson(String)}, de modo que el resto del núcleo (incl. la red de seguridad del
     * parser) sigue funcionando igual.
     */
    default String generateJson(String prompt, String jsonSchema) throws IntentException {
        return generateJson(prompt);
    }

    /** Genera texto libre (p. ej. el cuerpo de una nota redactada). */
    String generateText(String prompt) throws IntentException;
}
