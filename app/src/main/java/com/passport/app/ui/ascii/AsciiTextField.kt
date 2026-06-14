package com.passport.app.ui.ascii

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction

/**
 * Campo de texto estilo terminal: prompt `> ` (parametrizable → reutilizable sin prompt en
 * Resumen/Manual) + texto + cursor de bloque. Cuando está vacío, el caret nativo se vuelve
 * transparente y se muestra [BlinkingCursor] `▌`; al teclear, el caret nativo (en tinta) toma el
 * relevo (sigue el texto al editar). El VALOR contiene solo el texto del usuario; `> `, placeholder
 * y `▌` son visuales (silenciados a TalkBack). El nodo editable lleva su label.
 */
@Composable
fun AsciiTextField(
    value: String,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
    prompt: String = "> ",
    placeholder: String = "",
    label: String = "",
    enabled: Boolean = true,
) {
    val ink = MaterialTheme.colorScheme.onBackground
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    val bodyStyle = MaterialTheme.typography.bodyLarge
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled, // al desactivarse (flujo en curso) suelta el foco → cierra el teclado
        singleLine = true,
        textStyle = bodyStyle.copy(color = ink),
        cursorBrush = SolidColor(if (value.isEmpty()) Color.Transparent else ink),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = { onSend() }),
        modifier = modifier.semantics { contentDescription = label },
        decorationBox = { inner ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(prompt, color = grey, style = bodyStyle, modifier = Modifier.clearAndSetSemantics {})
                Box {
                    if (value.isEmpty() && placeholder.isNotEmpty()) {
                        Text(placeholder, color = grey, style = bodyStyle, modifier = Modifier.clearAndSetSemantics {})
                    }
                    inner()
                }
                if (value.isEmpty()) BlinkingCursor()
            }
        },
    )
}
