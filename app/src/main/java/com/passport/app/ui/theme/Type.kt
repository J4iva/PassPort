package com.passport.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Tipografía MONOESPACIADA en todo (alinea las cajas y el arte ASCII). Peso ligero, tracking
 * abierto e interlineado generoso: el aire es parte de la estética. Por ahora se usa la mono del
 * sistema (FontFamily.Monospace); cambiar a JetBrains Mono / IBM Plex Mono es un pulido posterior
 * (solo añadir el .ttf en res/font y sustituir la familia aquí).
 */
private val MonoFamily = FontFamily.Monospace

val PassportTypography = Typography(
    titleLarge = TextStyle(fontFamily = MonoFamily, fontWeight = FontWeight.Light, fontSize = 20.sp, letterSpacing = 1.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontFamily = MonoFamily, fontWeight = FontWeight.Light, fontSize = 16.sp, letterSpacing = 1.sp, lineHeight = 24.sp),
    bodyLarge = TextStyle(fontFamily = MonoFamily, fontWeight = FontWeight.Light, fontSize = 16.sp, letterSpacing = 0.5.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = MonoFamily, fontWeight = FontWeight.Light, fontSize = 14.sp, letterSpacing = 0.5.sp, lineHeight = 22.sp),
    labelSmall = TextStyle(fontFamily = MonoFamily, fontWeight = FontWeight.Normal, fontSize = 11.sp, letterSpacing = 2.sp, lineHeight = 16.sp),
)
