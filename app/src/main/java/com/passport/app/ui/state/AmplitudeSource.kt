package com.passport.app.ui.state

/**
 * Fuente de amplitudes para la onda ASCII. Valores en [0,1], longitud = nº de barras. [advance]
 * avanza un frame (lo llama el bucle de dibujo de la pantalla VOZ mientras se graba); [current]
 * devuelve SIEMPRE el mismo array reutilizado (cero asignaciones por frame), leído dentro del `draw`
 * del Canvas. La impl real ([com.passport.app.voice.MicRecorder]) desplaza la onda con el RMS del
 * micrófono.
 */
interface AmplitudeSource {
    fun advance()
    fun current(): FloatArray
}
