package com.passport.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable

/**
 * Tema raíz: monocromo, monoespaciado, sigue el modo claro/oscuro del sistema. Sin color dinámico
 * (rompería el look terminal). Alto contraste inherente (B/N) → cubre el mínimo de accesibilidad.
 */
@Composable
fun PassportTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkMonoColors else LightMonoColors,
        typography = PassportTypography,
        content = content,
    )
}
