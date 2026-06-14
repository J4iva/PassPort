package com.passport.app.ui.state

import kotlin.math.sin

/**
 * Fuente de amplitudes de audio para la onda ASCII. Valores en [0,1], longitud = nº de barras.
 * **Seam del micrófono** (Fase 6.4): la impl real leerá `AudioRecord` (RMS por ventana); aquí va
 * [FakeAmplitude]. `current()` devuelve SIEMPRE el mismo array reutilizado (cero asignaciones por
 * frame); el llamante lo lee dentro del `draw` del Canvas.
 */
interface AmplitudeSource {
    fun current(): FloatArray
}

/**
 * Amplitud simulada: paseo suave por suma de senos (determinista, sin `Math.random`). `advance()`
 * muta el buffer in situ una vez por frame mientras se graba.
 */
class FakeAmplitude(bars: Int) : AmplitudeSource {
    private val buf = FloatArray(bars)
    private var phase = 0f

    fun advance() {
        phase += 0.20f
        for (c in buf.indices) {
            val a = sin(phase + c * 0.55f) * 0.5f + 0.5f
            val b = sin(phase * 1.7f + c * 1.3f) * 0.5f + 0.5f
            buf[c] = (0.10f + 0.84f * a * b).coerceIn(0f, 1f) // rango amplio → barras con dinámica
        }
    }

    override fun current(): FloatArray = buf
}
