package com.passport.app.ui.ascii

/** Fuente única de glifos del sistema visual (monocromo, hiperminimalista). */
internal object Ascii {
    /** Rampa de bloques para onda de audio y barra de confianza (8 alturas parciales). */
    const val BLOCKS = "▁▂▃▄▅▆▇█"
    /**
     * Rampa de densidad de tinta con glifos MACIZOS (el espacio inicial = vacío). NO se usan
     * shade-blocks `░▒▓`: la mono del sistema los pinta como semitono punteado (aprendizaje inc.3).
     */
    const val RAMP = " .·:-=+*#%@█"
    const val CURSOR = "▌"
    const val TICK = "✓"
    const val CROSS = "✗"
    const val DOT = "·"
}
