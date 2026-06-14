package com.passport.app.llm

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import com.passport.core.intent.IntentException
import com.passport.core.intent.TextGenerator

/**
 * [TextGenerator] sobre **Gemma-3n on-device** con **LiteRT-LM**, el sucesor de MediaPipe LLM
 * Inference (que pasó a modo mantenimiento). Es la costura específica de la app Android; la lógica
 * de prompt/parseo vive en el núcleo ([com.passport.core.intent.LlmIntentExtractor]), reutilizada
 * tal cual del bot.
 *
 * El modelo (`.litertlm`, Gemma-3n E2B ~3 GB en disco) es pesado y su carga (`Engine.initialize()`)
 * puede tardar varios segundos: el [Engine] se crea **una sola vez** (ver [EngineHolder]) y se
 * reutiliza. Cada llamada abre una [com.google.ai.edge.litertlm.Conversation] nueva y la cierra, así
 * que la clasificación (JSON) y el cuerpo de la nota no comparten historial. Las llamadas son
 * **bloqueantes** → invocar desde un hilo de IO.
 *
 * [backend] por defecto **CPU** (máxima compatibilidad en gama media); GPU es más rápido donde el
 * driver lo soporta pero puede fallar en algunos móviles, así que se deja como elección explícita.
 */
class LiteRtTextGenerator(
    private val context: Context,
    private val modelPath: String,
    private val backend: Backend = Backend.CPU(),
) : TextGenerator {

    override fun generateJson(prompt: String): String = generate(prompt, temperature = 0.2)

    override fun generateText(prompt: String): String = generate(prompt, temperature = 0.4)

    private fun generate(prompt: String, temperature: Double): String {
        val engine = EngineHolder.engine(context, modelPath, backend)
        val conversationConfig = ConversationConfig(
            samplerConfig = SamplerConfig(
                topK = 40,
                topP = 0.95,
                temperature = temperature,
                seed = 0, // determinista para JSON estable
            ),
        )
        return try {
            val out = engine.createConversation(conversationConfig).use { conversation ->
                conversation.sendMessage(prompt).toString()
            }
            android.util.Log.i("PassPortGemma", "salida cruda (${out.length} chars): " + out.take(900))
            out
        } catch (e: Exception) {
            throw IntentException("Fallo de Gemma on-device: " + e.message, e)
        }
    }
}

/**
 * Crea el [Engine] de LiteRT-LM UNA sola vez por proceso (cargar el modelo es pesado y lento) y lo
 * reutiliza. Se pasa [Context.getCacheDir] como `cacheDir` para que las cargas siguientes sean más
 * rápidas. Vive lo que viva el proceso; el SO recupera la memoria al morir la app.
 */
object EngineHolder {

    @Volatile
    private var instance: Engine? = null

    @Volatile
    private var loadedPath: String? = null

    fun engine(context: Context, modelPath: String, backend: Backend): Engine {
        val current = instance
        if (current != null && loadedPath == modelPath) {
            return current
        }
        synchronized(this) {
            if (instance != null && loadedPath == modelPath) {
                return instance!!
            }
            instance?.close()
            val config = EngineConfig(
                modelPath = modelPath,
                backend = backend,
                maxNumTokens = 1024, // cabe el prompt de clasificación + JSON/cuerpo de nota
                cacheDir = context.applicationContext.cacheDir.absolutePath,
            )
            val created = Engine(config)
            created.initialize()
            instance = created
            loadedPath = modelPath
            return created
        }
    }
}
