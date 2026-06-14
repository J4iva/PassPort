package com.passport.app.llm

import android.content.Context
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession
import com.passport.core.intent.IntentException
import com.passport.core.intent.TextGenerator

/**
 * [TextGenerator] sobre **Gemma on-device** con MediaPipe LLM Inference. Es la costura específica
 * de la app Android; la lógica de prompt/parseo vive en el núcleo
 * ([com.passport.core.intent.LlmIntentExtractor]), reutilizada tal cual del bot.
 *
 * El modelo (`.task`) es pesado (~555 MB en disco, ~1,1 GB de RAM) y su carga es lenta: se carga
 * **una sola vez** (ver [GemmaHolder]) y se reutiliza. Las llamadas son **bloqueantes** → invocar
 * desde un hilo de IO.
 */
class MediaPipeTextGenerator(
    private val context: Context,
    private val modelPath: String,
) : TextGenerator {

    override fun generateJson(prompt: String): String = generate(prompt, temperature = 0.2f)

    override fun generateText(prompt: String): String = generate(prompt, temperature = 0.4f)

    private fun generate(prompt: String, temperature: Float): String {
        val engine = GemmaHolder.engine(context, modelPath)
        val sessionOptions = LlmInferenceSession.LlmInferenceSessionOptions.builder()
            .setTopK(40)
            .setTemperature(temperature)
            .setRandomSeed(0) // determinista para JSON estable
            .build()
        return try {
            val out = LlmInferenceSession.createFromOptions(engine, sessionOptions).use { session ->
                session.addQueryChunk(prompt)
                session.generateResponse()
            }
            android.util.Log.i("PassPortGemma", "salida cruda (${out.length} chars): " + out.take(900))
            out
        } catch (e: Exception) {
            throw IntentException("Fallo de Gemma on-device: " + e.message, e)
        }
    }
}

/**
 * Carga el [LlmInference] UNA sola vez por proceso (es pesado y lento de cargar) y lo reutiliza.
 * Vive lo que viva el proceso; el SO recupera la memoria al morir la app.
 */
object GemmaHolder {

    @Volatile
    private var instance: LlmInference? = null

    @Volatile
    private var loadedPath: String? = null

    fun engine(context: Context, modelPath: String): LlmInference {
        val current = instance
        if (current != null && loadedPath == modelPath) {
            return current
        }
        synchronized(this) {
            if (instance != null && loadedPath == modelPath) {
                return instance!!
            }
            instance?.close()
            val options = LlmInference.LlmInferenceOptions.builder()
                .setModelPath(modelPath)
                .setMaxTokens(1024) // cabe el prompt de clasificación + JSON/cuerpo de nota
                .setMaxTopK(64)
                .build()
            val created = LlmInference.createFromOptions(context.applicationContext, options)
            instance = created
            loadedPath = modelPath
            return created
        }
    }
}
