package com.passport.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import java.util.Locale

/** Marca de la app, en su caja natural (las dos P). Centralizada para que aparezca idéntica. */
@Composable
fun BrandWordmark(modifier: Modifier = Modifier) {
    Text(
        "PassPort",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
        textAlign = TextAlign.Center,
        modifier = modifier,
    )
}

/**
 * Etiqueta de sección/estado en MAYÚSCULAS (AUDIO, TAREA, ENTREGA…). Compose no pone mayúsculas vía
 * Typography, así que se hace aquí, con Locale fijo (evita el casing dependiente del idioma).
 */
@Composable
fun UppercaseLabel(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    style: TextStyle = MaterialTheme.typography.labelSmall,
) {
    Text(text.uppercase(Locale.ROOT), style = style, color = color, modifier = modifier)
}
