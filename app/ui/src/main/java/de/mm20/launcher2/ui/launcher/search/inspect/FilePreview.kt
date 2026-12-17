package de.mm20.launcher2.ui.launcher.search.inspect

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import de.mm20.launcher2.ktx.tryStartActivity
import de.mm20.launcher2.search.File
import de.mm20.launcher2.ui.launcher.search.command.PanesBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File as JavaFile

private val PreviewShape = RoundedCornerShape(16.dp)

/** A look at the file itself: the picture, or the first page of a PDF. Nothing for other files. */
@Composable
internal fun FilePreview(file: File, modifier: Modifier = Modifier) {
    val path = file.path ?: return
    val colors = LocalPaneColors.current
    val frame = modifier
        .fillMaxWidth()
        .heightIn(max = 260.dp)
        .clip(PreviewShape)
        .background(colors.tile)
    when {
        file.mimeType.startsWith("image/") -> AsyncImage(
            model = JavaFile(path),
            contentDescription = null,
            modifier = frame,
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter,
        )

        file.mimeType == "application/pdf" -> {
            val page by produceState<ImageBitmap?>(initialValue = null, path) {
                value = withContext(Dispatchers.IO) { firstPdfPage(path) }
            }
            page?.let {
                Image(
                    bitmap = it,
                    contentDescription = null,
                    modifier = frame,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                )
            }
        }
    }
}

/** Null if the file is not a PDF Android can read: damaged, locked with a password, or gone. */
private fun firstPdfPage(path: String, width: Int = 720): ImageBitmap? = try {
    val descriptor = ParcelFileDescriptor.open(JavaFile(path), ParcelFileDescriptor.MODE_READ_ONLY)
    // The renderer owns the descriptor from here and closes it.
    PdfRenderer(descriptor).use { renderer ->
        if (renderer.pageCount == 0) return null
        renderer.openPage(0).use { page ->
            val height = (width.toFloat() / page.width * page.height).toInt().coerceIn(1, width * 2)
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bitmap.asImageBitmap()
        }
    }
} catch (_: Exception) {
    null
}

internal object FileActions {

    private const val SamsungFiles = "com.sec.android.app.myfiles"
    private const val StorageDocuments = "com.android.externalstorage.documents"

    /** `/storage/emulated/0/Download/Bills` → `Download/Bills`. */
    fun displayFolder(folder: String): String {
        val root = Environment.getExternalStorageDirectory().absolutePath
        return folder.removePrefix(root).trim('/').ifEmpty { folder }
    }

    /** Shows [folder] in the device's file manager: Samsung's own if it is there, the system's otherwise. */
    fun openFolder(context: Context, folder: String): Boolean {
        val samsung = Intent("samsung.myfiles.intent.action.LAUNCH_MY_FILES")
            .setPackage(SamsungFiles)
            .putExtra("samsung.myfiles.intent.extra.START_PATH", folder)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (samsung.resolveActivity(context.packageManager) != null && context.tryStartActivity(samsung)) return true

        val root = Environment.getExternalStorageDirectory().absolutePath
        if (!folder.startsWith(root)) return false
        val document = DocumentsContract.buildDocumentUri(StorageDocuments, "primary:${folder.removePrefix(root).trim('/')}")
        return context.tryStartActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(document, DocumentsContract.Document.MIME_TYPE_DIR)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun openInPanes(context: Context, path: String, mimeType: String): Boolean = try {
        val uri = FileProvider.getUriForFile(context, "${context.applicationContext.packageName}.fileprovider", JavaFile(path))
        PanesBridge.openFile(context, uri, mimeType)
    } catch (_: IllegalArgumentException) {
        // Outside the folders the launcher is allowed to share.
        false
    }
}
