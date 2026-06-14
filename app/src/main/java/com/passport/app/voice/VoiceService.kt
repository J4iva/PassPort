package com.passport.app.voice

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Fallo de la transcripción (sin modelo / audio vacío / no reconocido): mensaje apto para el usuario. */
class VoiceException(message: String) : Exception(message)

/**
 * Orquestador del STT on-device (paralelo a `IntentService`): recibe el PCM grabado y devuelve el
 * texto. Centraliza la carga del modelo Vosk ([VoskModelHolder]) y corre la transcripción en
 * [Dispatchers.IO]. Seguridad: el audio es no confiable pero NO sale del dispositivo (transcripción
 * 100% offline) ni se persiste; los mensajes de error son genéricos (sin detalles internos).
 */
class VoiceService(context: Context) {
    private val appContext = context.applicationContext

    /** PCM mono/16 kHz/s16le → texto. La 1ª llamada desempaqueta + carga el modelo (segundos). */
    suspend fun transcribe(pcm16: ByteArray): String = withContext(Dispatchers.IO) {
        if (pcm16.isEmpty()) throw VoiceException("No se grabó audio.")
        val model = try {
            VoskModelHolder.model(appContext)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            // Incluye errores de carga NATIVA (UnsatisfiedLinkError/LinkageError), que NO son
            // Exception: si no se capturan, escapan del catch del flujo y tumban la app.
            throw VoiceException("No se pudo cargar el modelo de voz.")
        }
        try {
            VoskAndroidTranscriber(model).transcribe(pcm16)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            throw VoiceException("No te he entendido, inténtalo otra vez.")
        }
    }
}
