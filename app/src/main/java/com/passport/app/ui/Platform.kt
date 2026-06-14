package com.passport.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Pequeños puentes con la plataforma compartidos por AJUSTES y el WELCOME (antes privados en
 * `SettingsScreen`): copiar el `user_code` al portapapeles y abrir el navegador en la URL de
 * verificación del Device Flow de GitHub.
 */
internal fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("user_code", text))
}

internal fun openBrowser(context: Context, url: String) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
