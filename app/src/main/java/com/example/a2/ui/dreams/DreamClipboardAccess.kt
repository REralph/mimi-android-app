package com.example.a2.ui.dreams

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context

/** What was found on the system clipboard when Paste was pressed. */
sealed interface ClipboardRead {
    data class Text(val value: String) : ClipboardRead
    /** Nothing on the clipboard at all. */
    data object Empty : ClipboardRead
    /** Something is there but it isn't text (an image, a file, …). */
    data object Unsupported : ClipboardRead
}

/** Reads the current clipboard as plain text. Only ever called from a button press, i.e. while the
 * app is in the foreground — the only time Android lets an app read the clipboard. */
fun readClipboard(context: Context): ClipboardRead {
    val manager = context.getSystemService(ClipboardManager::class.java) ?: return ClipboardRead.Empty
    val clip = runCatching { manager.primaryClip }.getOrNull() ?: return ClipboardRead.Empty
    if (clip.itemCount == 0) return ClipboardRead.Empty
    if (!clip.description.hasMimeType("text/*")) return ClipboardRead.Unsupported
    val text = runCatching { clip.getItemAt(0).coerceToText(context)?.toString() }.getOrNull()
    return if (text.isNullOrEmpty()) ClipboardRead.Empty else ClipboardRead.Text(text)
}

/** Puts [text] on the system clipboard. Returns false if Android refused. */
fun writeClipboard(context: Context, label: String, text: String): Boolean {
    val manager = context.getSystemService(ClipboardManager::class.java) ?: return false
    return runCatching { manager.setPrimaryClip(ClipData.newPlainText(label, text)) }.isSuccess
}
