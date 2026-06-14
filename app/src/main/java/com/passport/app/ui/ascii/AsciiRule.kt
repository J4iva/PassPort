package com.passport.app.ui.ascii

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp

/** Regla hairline horizontal (la línea fina de separación). Decorativa → oculta a TalkBack. */
@Composable
fun AsciiRule(modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.outline
    Box(
        modifier
            .fillMaxWidth()
            .height(1.dp)
            .drawBehind {
                drawLine(color, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), strokeWidth = size.height)
            }
            .clearAndSetSemantics {},
    )
}
