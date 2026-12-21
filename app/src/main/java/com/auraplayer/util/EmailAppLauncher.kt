package com.auraplayer.util

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Abre la app de correo del dispositivo para que el usuario encuentre el mensaje de
 * verificación (incluida la carpeta Spam/No deseado). Devuelve false si no hay app.
 */
fun openEmailInbox(context: Context): Boolean {
    val candidates = listOf(
        Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_APP_EMAIL)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        },
        Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        },
        Intent(Intent.ACTION_VIEW, Uri.parse("https://mail.google.com/")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    )
    for (intent in candidates) {
        val launched = runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        if (launched) return true
    }
    return false
}
