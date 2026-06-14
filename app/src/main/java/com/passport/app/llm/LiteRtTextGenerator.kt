package com.passport.app.llm

import android.content.Context
import com.passport.app.BuildConfig
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.OpenApiTool
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.tool
import com.passport.core.intent.IntentException
import com.passport.core.intent.TextGenerator
import java.util.concurrent.atomic.AtomicReference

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

    /**
     * Variante con **constrained decoding** para la clasificación (Fase B). Define un tool cuyo
     * esquema es el [jsonSchema] del núcleo y captura los argumentos que el modelo le pasa: el
     * runtime de LiteRT-LM fuerza esos argumentos al esquema, así que el JSON es válido **por
     * construcción** (mata el "vuelca el menú" sin depender de que el 1B/2B obedezca el prompt). Si
     * el modelo no llega a emitir la llamada al tool (Gemma-3n no es FunctionGemma, puede no hacerlo
     * siempre), se cae a su texto libre y la **red de seguridad del parser** del núcleo lo maneja
     * como hasta ahora. Bloqueante → invocar desde un hilo de IO.
     */
    override fun generateJson(prompt: String, jsonSchema: String): String {
        val engine = EngineHolder.engine(context, modelPath, backend)
        val captured = AtomicReference<String>()
        val intentTool = object : OpenApiTool {
            override fun getToolDescriptionJsonString(): String =
                """{"name":"registrar_intencion","description":"Registra la intención clasificada del mensaje del usuario.","parameters":$jsonSchema}"""

            override fun execute(paramsJsonString: String): String {
                captured.compareAndSet(null, paramsJsonString) // nos quedamos con la 1ª llamada
                return "ok"
            }
        }
        val config = ConversationConfig(
            tools = listOf(tool(intentTool)),
            samplerConfig = SamplerConfig(topK = 40, topP = 0.95, temperature = 0.2, seed = 0),
        )
        return try {
            val text = engine.createConversation(config).use { conversation ->
                conversation.sendMessage(prompt).toString()
            }
            val out = (captured.get() ?: text).trim()
            // CONTINGENCIA: la salida deriva del texto del usuario (notas/datos personales). Solo se
            // loguea su LONGITUD y solo en debug; el contenido NUNCA va a logcat ("100% on-device").
            if (BuildConfig.DEBUG) android.util.Log.i("PassPortGemma", "json constrained: ${out.length} chars")
            out
        } catch (e: Exception) {
            throw IntentException("Fallo de Gemma on-device (constrained): " + e.message, e)
        }
    }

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
            // CONTINGENCIA: ver nota en generateJson — solo longitud y solo en debug.
            if (BuildConfig.DEBUG) android.util.Log.i("PassPortGemma", "salida cruda: ${out.length} chars")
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
