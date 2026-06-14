package com.passport.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.passport.app.ui.AppRoot
import com.passport.app.ui.theme.PassportTheme
import com.passport.app.ui.theme.ThemeMode

/**
 * Host único de la app. Toda la UI vive en Compose bajo [PassportTheme] + [AppRoot]
 * (pager de 4 paneles: ajustes · audio · chat · manual). El modo de apariencia
 * (claro/oscuro/sistema) se hoistea aquí como estado: AJUSTES lo cambia vía callback y se
 * recompone el tema al instante; persiste en [AppPrefs.themeMode]. El flujo legacy de
 * configuración se conserva en `ui/screen/settings/LegacySettingsContent.kt`; AJUSTES
 * (`ui/screen/settings/SettingsScreen.kt`) lo supersede con la estética terminal.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val prefs = remember { AppPrefs(this) }
            var themeMode by remember { mutableStateOf(prefs.themeMode) }
            val dark = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            PassportTheme(darkTheme = dark) {
                AppRoot(
                    themeMode = themeMode,
                    onThemeMode = { themeMode = it; prefs.themeMode = it },
                )
            }
        }
    }
}
