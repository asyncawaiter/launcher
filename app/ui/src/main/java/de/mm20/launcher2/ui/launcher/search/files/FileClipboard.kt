package de.mm20.launcher2.ui.launcher.search.files

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.core.content.getSystemService
import de.mm20.launcher2.ui.R
import java.io.File

/**
 * Puts a file itself on the clipboard, not its name or path, so it can be pasted into a chat, a
 * browser field or the keyboard's clipboard strip.
 */
internal object FileClipboard {

    /**
     * Where a media store row is on disk, or null if it is not a readable file there.
     *
     * @param data the row's own path, when the media store gives one.
     * @param relativePath the row's folder under [storageRoot], such as `Pictures/Screenshots/`.
     * @param isFile tells whether a path is a file that exists. Replaced in tests.
     */
    fun localPath(
        data: String?,
        storageRoot: String,
        relativePath: String,
        name: String,
        isFile: (String) -> Boolean = { File(it).isFile },
    ): String? {
        val fromFolder = if (name.isBlank()) null else File(File(storageRoot, relativePath), name).path
        return listOfNotNull(data?.takeIf { it.isNotBlank() }, fromFolder).firstOrNull(isFile)
    }

    /**
     * Copies the file. The launcher's own provider is tried first: the app pasted into is given
     * read access to a URI only by the app that owns it, and the launcher does not own the media
     * store's. [fallback] is used for a file with no path, or one outside what the provider shares.
     *
     * @return false if nothing reached the clipboard.
     */
    fun copy(context: Context, label: String, path: String?, fallback: Uri? = null): Boolean {
        val clipboard = context.getSystemService<ClipboardManager>() ?: return false
        val shared = path?.let { providerUri(context, it) }
        for (uri in listOfNotNull(shared, fallback)) {
            try {
                // newUri asks the provider for the file's type, which is what lets a keyboard or
                // a chat offer the clip as a picture.
                clipboard.setPrimaryClip(ClipData.newUri(context.contentResolver, label, uri))
                return true
            } catch (_: RuntimeException) {
                // This URI cannot be read or handed on. Try the next one.
            }
        }
        return false
    }

    /**
     * [copy], and tells the user what the system does not. From Android 13 the system shows its
     * own preview of what was copied, so success is only announced before that; a failure always is.
     */
    fun copyAndReport(context: Context, label: String, path: String?, fallback: Uri? = null): Boolean {
        val copied = copy(context, label, path, fallback)
        when {
            !copied -> Toast.makeText(context, R.string.search_file_copy_failed, Toast.LENGTH_SHORT).show()
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU -> Toast.makeText(
                context,
                context.getString(R.string.command_copied_value, label),
                Toast.LENGTH_SHORT,
            ).show()
        }
        return copied
    }

    /**
     * Returns a launcher-owned [FileProvider] URI when [path] is shareable, so target apps
     * (WhatsApp, Gmail, T3 Code, etc.) reliably receive `FLAG_GRANT_READ_URI_PERMISSION`, falling
     * back to [fallback] otherwise.
     */
    fun shareableUri(context: Context, path: String?, fallback: Uri): Uri =
        providerUriOrNull(context, path) ?: fallback

    /**
     * Returns a launcher-owned [FileProvider] URI for [path], or null if [path] is missing or
     * outside the folders declared in `provider_paths.xml`.
     */
    fun providerUriOrNull(context: Context, path: String?): Uri? =
        path?.takeIf { it.isNotBlank() }?.let { providerUri(context, it) }

    private fun providerUri(context: Context, path: String): Uri? = try {
        FileProvider.getUriForFile(context, "${context.applicationContext.packageName}.fileprovider", File(path))
    } catch (_: IllegalArgumentException) {
        // Outside the folders the launcher is allowed to share.
        null
    }
}
