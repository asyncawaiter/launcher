package de.mm20.launcher2.ui.launcher.search.deck

import android.content.ClipDescription
import android.content.ClipboardManager
import android.os.Build
import android.view.textclassifier.TextClassifier
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.getSystemService
import androidx.lifecycle.compose.LifecycleResumeEffect

/** What the clipboard holds, as far as Android will say without handing over the text. */
internal enum class ClipKind { Text, Link, Phone, Email, Address }

/**
 * Whether the clipboard holds text, and what kind, without reading it. Only the clip's
 * description is ever looked at here. Reading the clip itself is what makes Android show its
 * "pasted from your clipboard" notice, so that waits until the user taps Paste and calls [read].
 */
internal class ClipboardPeek(private val manager: ClipboardManager?) {
    var kind by mutableStateOf<ClipKind?>(null)
        private set

    val hasText: Boolean get() = kind != null

    fun refresh() {
        kind = try {
            manager?.primaryClipDescription?.let { kindOf(it) }
        } catch (_: RuntimeException) {
            null
        }
    }

    /** The clipboard's text. Call only in answer to a tap. */
    fun read(): String? = try {
        manager?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()?.trim()
            ?.takeIf { it.isNotEmpty() }
    } catch (_: RuntimeException) {
        null
    }

    private fun kindOf(description: ClipDescription): ClipKind? {
        // A copied picture or file is a URI clip, which also lists "text/uri-list". It is not text.
        val isText = hasPasteableText((0 until description.mimeTypeCount).map { description.getMimeType(it) })
        if (!isText) return null
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return ClipKind.Text
        // Android classifies copied text on its own and records the result in the description.
        if (description.classificationStatus != ClipDescription.CLASSIFICATION_COMPLETE) return ClipKind.Text
        fun confident(type: String) = description.getConfidenceScore(type) >= 0.6f
        return when {
            confident(TextClassifier.TYPE_URL) -> ClipKind.Link
            confident(TextClassifier.TYPE_PHONE) -> ClipKind.Phone
            confident(TextClassifier.TYPE_EMAIL) -> ClipKind.Email
            confident(TextClassifier.TYPE_ADDRESS) -> ClipKind.Address
            else -> ClipKind.Text
        }
    }
}

@Composable
internal fun rememberClipboardPeek(): ClipboardPeek {
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService<ClipboardManager>() }
    val peek = remember(manager) { ClipboardPeek(manager) }

    DisposableEffect(manager) {
        val listener = ClipboardManager.OnPrimaryClipChangedListener { peek.refresh() }
        manager?.addPrimaryClipChangedListener(listener)
        onDispose { manager?.removePrimaryClipChangedListener(listener) }
    }
    // The clipboard can only be inspected while the launcher is in front.
    LifecycleResumeEffect(peek) {
        peek.refresh()
        onPauseOrDispose { }
    }
    return peek
}
