package com.passport.app.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Paleta MONOCROMA pura. El foco / la selección se logra subiendo de gris a tinta plena (no
 * coloreando). El gris secundario CUMPLE WCAG AA (>=4.5:1) como texto normal sobre el fondo:
 * #949494 sobre #0A0A0A ≈ 6:1 (oscuro) y #6B6B6B sobre #FAFAFA ≈ 4.8:1 (claro) — se subió tras
 * detectar que #6E6E6E/#8A8A8A fallaban (3.9/3.3:1). La cruz (rechazar) destacará por peso/densidad,
 * no por color → `error` mapea a la misma tinta.
 */
internal object Mono {
    // Oscuro
    val DarkBg = Color(0xFF0A0A0A)      // negro casi puro
    val DarkInk = Color(0xFFEDEDED)     // tinta plena (texto / elemento activo)
    val DarkRule = Color(0xFF949494)    // reglas / texto secundario (AA ~6:1 sobre el fondo)
    // Claro
    val LightBg = Color(0xFFFAFAFA)
    val LightInk = Color(0xFF141414)
    val LightRule = Color(0xFF6B6B6B)   // reglas / texto secundario (AA ~4.8:1 sobre el fondo)
}

val DarkMonoColors = darkColorScheme(
    background = Mono.DarkBg,
    onBackground = Mono.DarkInk,
    surface = Mono.DarkBg,
    onSurface = Mono.DarkInk,
    surfaceVariant = Mono.DarkBg,
    onSurfaceVariant = Mono.DarkRule,
    primary = Mono.DarkInk,
    onPrimary = Mono.DarkBg,
    outline = Mono.DarkRule,
    error = Mono.DarkInk,
    onError = Mono.DarkBg,
)

val LightMonoColors = lightColorScheme(
    background = Mono.LightBg,
    onBackground = Mono.LightInk,
    surface = Mono.LightBg,
    onSurface = Mono.LightInk,
    surfaceVariant = Mono.LightBg,
    onSurfaceVariant = Mono.LightRule,
    primary = Mono.LightInk,
    onPrimary = Mono.LightBg,
    outline = Mono.LightRule,
    error = Mono.LightInk,
    onError = Mono.LightBg,
)
