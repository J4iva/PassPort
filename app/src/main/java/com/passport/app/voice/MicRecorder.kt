package com.passport.app.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import com.passport.app.ui.state.AmplitudeSource
import java.io.ByteArrayOutputStream
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Captura de micrófono para las notas de voz. Lee PCM mono/16 kHz/s16le con [AudioRecord] (lo que
 * espera el `Transcriber`, sin decodificación) en un hilo propio, acumulándolo en un buffer en
 * memoria y calculando el RMS por ventana para mover la onda ASCII (implementa [AmplitudeSource]).
 *
 * Seguridad (modo contingencia): el llamante DEBE tener concedido `RECORD_AUDIO` antes de [start]
 * (de ahí `@SuppressLint`). Topes duros de duración y de bytes (audio = entrada no confiable, §8.6);
 * el PCM **nunca se escribe a disco** y el buffer se vacía al entregarlo en [stop].
 */
class MicRecorder(private val barCount: Int) : AmplitudeSource {

    @Volatile private var capturing = false
    @Volatile private var level = 0f          // RMS suavizado (escrito por el hilo de captura)
    private var displayLevel = 0f             // nivel mostrado, glide hacia [level] (solo hilo de UI)
    private var record: AudioRecord? = null
    private var thread: Thread? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    /**
     * Se invoca UNA sola vez, en el hilo principal, cuando la grabación alcanza el tope duro
     * (~60 s, [MAX_PCM_BYTES]). El llamante debe finalizar (llamar a [stop] y entregar el PCM) para
     * que el micro NO quede abierto sin límite real (privacidad/batería). Asignar `null` lo desarma.
     */
    @Volatile var onLimitReached: (() -> Unit)? = null

    private val bars = FloatArray(barCount)            // onda (se escribe solo en el hilo de UI vía advance)
    private val pcm = ByteArrayOutputStream(64 * 1024) // buffer del PCM (acotado), nunca va a disco

    /** Arranca la captura. No-op si ya está grabando o si el micro no inicializa. */
    @SuppressLint("MissingPermission") // el llamante garantiza RECORD_AUDIO concedido
    fun start() {
        if (capturing) return
        synchronized(pcm) { pcm.reset() }
        val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL, ENCODING)
        if (minBuf <= 0) return
        val ar = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            SAMPLE_RATE, CHANNEL, ENCODING, maxOf(minBuf, CHUNK_BYTES * 2),
        )
        if (ar.state != AudioRecord.STATE_INITIALIZED) {
            ar.release()
            return
        }
        record = ar
        capturing = true
        level = 0f
        displayLevel = 0f
        ar.startRecording()
        thread = Thread { captureLoop(ar) }.apply { isDaemon = true; start() }
    }

    private fun captureLoop(ar: AudioRecord) {
        val chunk = ByteArray(CHUNK_BYTES)
        var total = 0
        // El hilo es propio (no de corrutinas): un fallo del micro NO debe tumbar la app → se traga
        // y se deja de capturar; `stop()` devolverá lo grabado hasta el fallo.
        try {
            while (capturing) {
                val n = ar.read(chunk, 0, chunk.size)
                if (n <= 0) continue
                // Suavizado del nivel (low-pass): quita los picos bruscos del RMS instantáneo.
                level = level * 0.5f + rms(chunk, n) * 0.5f
                // Tope duro de bytes (≈ MAX_SECONDS): defensa frente a audio sin fin.
                val take = min(n, MAX_PCM_BYTES - total)
                if (take > 0) {
                    synchronized(pcm) { pcm.write(chunk, 0, take) }
                    total += take
                }
                if (total >= MAX_PCM_BYTES) {
                    // Parada DURA real: deja de capturar y avisa a la UI (en main) para que finalice y
                    // libere el micro. Antes el bucle seguía leyendo del micro indefinidamente tras el
                    // tope; ahora se corta de verdad.
                    capturing = false
                    val cb = onLimitReached
                    if (cb != null) mainHandler.post { cb() }
                    break
                }
            }
        } catch (t: Throwable) {
            capturing = false
            level = 0f
        }
    }

    /** Para la captura y entrega el PCM acumulado; vacía el buffer (no conservar audio en memoria). */
    fun stop(): ByteArray {
        capturing = false
        thread?.join(500)
        thread = null
        record?.let { runCatching { it.stop() }; it.release() }
        record = null
        level = 0f
        return synchronized(pcm) {
            val out = pcm.toByteArray()
            pcm.reset()
            out
        }
    }

    override fun advance() {
        // Glide por frame hacia el nivel actual: independiza la onda de la cadencia de captura
        // (~100 ms) → fluye en vez de dar saltos. Desplaza e inserta el valor suavizado a la derecha.
        displayLevel += (level - displayLevel) * GLIDE
        System.arraycopy(bars, 1, bars, 0, bars.size - 1)
        bars[bars.size - 1] = displayLevel.coerceIn(0f, 1f)
    }

    override fun current(): FloatArray = bars

    /** RMS de un bloque s16le → [0,1] con algo de ganancia para que la onda tenga dinámica. */
    private fun rms(buf: ByteArray, len: Int): Float {
        var sum = 0.0
        var i = 0
        while (i + 1 < len) {
            val s = (buf[i + 1].toInt() shl 8) or (buf[i].toInt() and 0xff) // signed s16le
            sum += (s.toDouble() * s)
            i += 2
        }
        val count = (len / 2).coerceAtLeast(1)
        val norm = sqrt(sum / count) / 32768.0
        return (norm * GAIN).coerceIn(0.0, 1.0).toFloat()
    }

    private companion object {
        const val SAMPLE_RATE = 16_000
        const val CHANNEL = AudioFormat.CHANNEL_IN_MONO
        const val ENCODING = AudioFormat.ENCODING_PCM_16BIT
        const val MAX_SECONDS = 60
        const val MAX_PCM_BYTES = MAX_SECONDS * SAMPLE_RATE * 2 // s16le = 2 bytes/muestra
        const val CHUNK_BYTES = 3_200                            // ≈100 ms @ 16 kHz s16le
        const val GAIN = 1.8                                     // headroom: que la voz no sature el halo
        const val GLIDE = 0.22f                                  // suavidad del glide por frame de la onda
    }
}
