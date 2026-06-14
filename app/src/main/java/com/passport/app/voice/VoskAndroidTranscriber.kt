package com.passport.app.voice

import android.content.Context
import android.content.res.AssetManager
import com.google.gson.JsonParser
import com.passport.core.stt.Transcriber
import com.passport.core.stt.TranscriptionException
import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File

/**
 * STT on-device con Vosk en Android. Implementa el contrato portable [Transcriber] del núcleo
 * reusando la MISMA API `org.vosk.Model`/`Recognizer` que el `VoskTranscriber` del bot de escritorio:
 * un [Recognizer] nuevo por transcripción (barato, estado limpio) sobre un [Model] compartido. El PCM
 * de entrada ya viene mono/16 kHz/s16le del micrófono, así que no hay decodificación previa.
 */
class VoskAndroidTranscriber(private val model: Model) : Transcriber {

    override fun transcribe(pcm16: ByteArray): String {
        if (pcm16.isEmpty()) throw TranscriptionException("Audio vacío")
        try {
            Recognizer(model, SAMPLE_RATE).use { rec ->
                rec.acceptWaveForm(pcm16, pcm16.size) // audio corto: se alimenta de una vez
                val res = JsonParser.parseString(rec.finalResult).asJsonObject
                return if (res.has("text")) res.get("text").asString.trim() else ""
            }
        } catch (e: TranscriptionException) {
            throw e
        } catch (e: Exception) {
            throw TranscriptionException("Fallo al transcribir con Vosk", e)
        }
    }

    private companion object {
        const val SAMPLE_RATE = 16_000f
    }
}

/**
 * Carga ÚNICA del [Model] de Vosk (memoria nativa pesada), análogo a `EngineHolder` del LLM. En el
 * 1er uso desempaqueta el modelo bundleado en `assets/model-es` a almacenamiento interno (Vosk exige
 * una ruta de fichero real) y lo cachea para todo el proceso. Thread-safe (double-check locking).
 */
object VoskModelHolder {

    @Volatile private var model: Model? = null

    fun model(context: Context): Model {
        model?.let { return it }
        return synchronized(this) {
            model ?: run {
                LibVosk.setLogLevel(LogLevel.WARNINGS) // silenciar el log nativo verboso
                val dir = ensureUnpacked(context.applicationContext)
                Model(dir.absolutePath).also { model = it }
            }
        }
    }

    /** Copia `assets/model-es` → `filesDir/vosk-model-es` una sola vez (marca por versión). */
    private fun ensureUnpacked(context: Context): File {
        val target = File(context.filesDir, MODEL_DIR)
        val marker = File(target, MARKER)
        if (marker.exists()) return target
        if (target.exists()) target.deleteRecursively()
        copyAsset(context.assets, ASSET_DIR, target)
        marker.writeText("ok")
        return target
    }

    /** Copia recursiva de un árbol de assets a disco. `list()` vacío ⇒ es un fichero. */
    private fun copyAsset(am: AssetManager, path: String, dest: File) {
        val children = am.list(path)
        if (children.isNullOrEmpty()) {
            dest.parentFile?.mkdirs()
            am.open(path).use { input -> dest.outputStream().use { input.copyTo(it) } }
        } else {
            dest.mkdirs()
            for (child in children) copyAsset(am, "$path/$child", File(dest, child))
        }
    }

    private const val ASSET_DIR = "model-es"
    private const val MODEL_DIR = "vosk-model-es"
    private const val MARKER = ".unpacked-small-es-0.42"
}
