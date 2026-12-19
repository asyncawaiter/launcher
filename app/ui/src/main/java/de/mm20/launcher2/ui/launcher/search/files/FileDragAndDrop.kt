package de.mm20.launcher2.ui.launcher.search.files

import android.content.ClipData
import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Point
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import android.view.View
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import de.mm20.launcher2.search.File
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.search.command.RecentMediaItem
import de.mm20.launcher2.ui.utils.formatFileSize
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Starts a system-wide Android drag-and-drop session ([View.DRAG_FLAG_GLOBAL] +
 * [View.DRAG_FLAG_GLOBAL_URI_READ]) for any local image, screenshot, or file so the user can
 * long-press with one finger, switch to an open app (T3 Code, WhatsApp, Gmail, Gemini, etc.) with
 * the other finger (or drag across split-screen), and drop directly into an open conversation.
 */
internal object FileDragAndDrop {

    const val DRAG_FLAGS: Int = View.DRAG_FLAG_GLOBAL or View.DRAG_FLAG_GLOBAL_URI_READ

    private val EXTENSION_MIMES = mapOf(
        "png" to "image/png",
        "jpg" to "image/jpeg",
        "jpeg" to "image/jpeg",
        "webp" to "image/webp",
        "gif" to "image/gif",
        "heic" to "image/heic",
        "heif" to "image/heif",
        "bmp" to "image/bmp",
        "svg" to "image/svg+xml",
        "pdf" to "application/pdf",
        "txt" to "text/plain",
        "md" to "text/markdown",
        "csv" to "text/csv",
        "json" to "application/json",
        "xml" to "application/xml",
        "html" to "text/html",
        "zip" to "application/zip",
        "gz" to "application/gzip",
        "tar" to "application/x-tar",
        "7z" to "application/x-7z-compressed",
        "rar" to "application/vnd.rar",
        "apk" to "application/vnd.android.package-archive",
        "doc" to "application/msword",
        "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "xls" to "application/vnd.ms-excel",
        "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "ppt" to "application/vnd.ms-powerpoint",
        "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "mp4" to "video/mp4",
        "mkv" to "video/x-matroska",
        "webm" to "video/webm",
        "mov" to "video/quicktime",
        "mp3" to "audio/mpeg",
        "m4a" to "audio/mp4",
        "wav" to "audio/wav",
        "ogg" to "audio/ogg",
        "flac" to "audio/flac",
    )

    /**
     * Picks the most specific MIME type available so Chromium/PWAs (T3 Code, web composers) and
     * native chat/mail apps immediately accept the dropped file.
     */
    internal fun resolveMimeType(
        providerMime: String?,
        knownMime: String?,
        fileName: String,
    ): String {
        val cleanProvider = providerMime?.trim()?.takeIf {
            it.isNotEmpty() && !isGenericMime(it)
        }
        if (cleanProvider != null) return cleanProvider

        val cleanKnown = knownMime?.trim()?.takeIf {
            it.isNotEmpty() && !isGenericMime(it)
        }
        if (cleanKnown != null) return cleanKnown

        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return EXTENSION_MIMES[ext]
            ?: knownMime?.trim()?.takeIf { it.isNotEmpty() && it != "*/*" }
            ?: "application/octet-stream"
    }

    private fun isGenericMime(mime: String): Boolean =
        mime == "*/*" || mime.equals("application/octet-stream", ignoreCase = true)

    internal fun canDragLocalFile(path: String?, isDirectory: Boolean): Boolean =
        !isDirectory && !path.isNullOrBlank()

    @DrawableRes
    internal fun iconForMime(mimeType: String): Int = when {
        mimeType.startsWith("image/") -> R.drawable.photo_24px
        mimeType == "application/pdf" -> R.drawable.docs_24px
        mimeType == "application/vnd.android.package-archive" -> R.drawable.android_24px
        mimeType.contains("zip") || mimeType.contains("tar") || mimeType.contains("compressed") ->
            R.drawable.folder_zip_24px

        else -> R.drawable.description_24px
    }

    /**
     * Starts a global drag for a [RecentMediaItem] (Screenshot, Image, or File).
     * Returns true if the system accepted and started the drag session.
     */
    fun startDrag(
        view: View,
        file: RecentMediaItem,
        previewBitmap: Bitmap? = null,
    ): Boolean {
        val context = view.context
        val uri = FileClipboard.shareableUri(context, file.filePath, file.contentUri)
        return startUriDrag(
            view = view,
            uri = uri,
            label = file.name,
            knownMime = file.mimeType,
            sizeBytes = file.sizeBytes,
            typeIcon = file.typeIcon,
            previewBitmap = if (file.isImage) previewBitmap else null,
        )
    }

    /**
     * Starts a global drag for a local [File] search result (non-directory with a local path).
     * Returns false for directories or remote/cloud files so callers can fall back cleanly.
     */
    fun startDrag(
        view: View,
        file: File,
        previewBitmap: Bitmap? = null,
    ): Boolean {
        if (!canDragLocalFile(file.path, file.isDirectory)) return false
        val context = view.context
        val uri = FileClipboard.providerUriOrNull(context, file.path) ?: return false
        val label = file.labelOverride ?: file.label
        return startUriDrag(
            view = view,
            uri = uri,
            label = label,
            knownMime = file.mimeType,
            sizeBytes = file.size,
            typeIcon = iconForMime(file.mimeType),
            previewBitmap = if (file.mimeType.startsWith("image/")) previewBitmap else null,
        )
    }

    private fun startUriDrag(
        view: View,
        uri: Uri,
        label: String,
        knownMime: String,
        sizeBytes: Long,
        @DrawableRes typeIcon: Int,
        previewBitmap: Bitmap?,
    ): Boolean {
        if (uri.scheme != ContentResolver.SCHEME_CONTENT) return false
        val context = view.context
        val providerMime = runCatching { context.contentResolver.getType(uri) }.getOrNull()
        val mime = resolveMimeType(providerMime, knownMime, label)
        val clipData = ClipData(label, arrayOf(mime), ClipData.Item(uri))
        val shadow = FileDragShadowBuilder(
            context = context,
            label = label,
            sizeBytes = sizeBytes,
            typeIcon = typeIcon,
            previewBitmap = previewBitmap?.takeUnless { it.isRecycled },
        )
        return runCatching {
            view.startDragAndDrop(clipData, shadow, null, DRAG_FLAGS)
        }.getOrDefault(false)
    }
}

/**
 * Floating drag shadow rendered by the system WindowManager while the user drags a file across
 * apps: a crisp rounded thumbnail for screenshots/images, or a compact obsidian glass file pill
 * with icon, filename, and extension/size metadata for non-image files.
 */
private class FileDragShadowBuilder(
    private val context: Context,
    private val label: String,
    private val sizeBytes: Long,
    @DrawableRes private val typeIcon: Int,
    private val previewBitmap: Bitmap?,
) : View.DragShadowBuilder() {

    private val displayMetrics = context.resources.displayMetrics

    private fun dp(value: Float): Float = value * displayMetrics.density
    private fun sp(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, displayMetrics)

    private val useThumbnail: Boolean
        get() = previewBitmap != null && !previewBitmap.isRecycled &&
            previewBitmap.width > 0 && previewBitmap.height > 0

    private val thumbSizePx: Int = dp(96f).roundToInt()
    private val pillHeightPx: Int = dp(54f).roundToInt()

    private val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F5F7FA")
        textSize = sp(13f)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#A6B0C2")
        textSize = sp(10.5f)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private val pillMeta: String by lazy {
        val ext = label.substringAfterLast('.', "").uppercase(Locale.ROOT).take(6)
        val size = if (sizeBytes > 0L) formatFileSize(context, sizeBytes) else ""
        listOf(ext, size).filter { it.isNotEmpty() }.joinToString(" · ")
    }

    private val pillWidthPx: Int by lazy {
        val stem = label.substringBeforeLast('.').ifBlank { label }
        val textW = max(titlePaint.measureText(stem), metaPaint.measureText(pillMeta))
        val chromeW = dp(10f + 34f + 10f + 14f)
        (chromeW + textW).roundToInt().coerceIn(dp(172f).roundToInt(), dp(236f).roundToInt())
    }

    override fun onProvideShadowMetrics(outShadowSize: Point, outShadowTouchPoint: Point) {
        if (useThumbnail) {
            outShadowSize.set(thumbSizePx, thumbSizePx)
            outShadowTouchPoint.set(thumbSizePx / 2, thumbSizePx / 2)
        } else {
            outShadowSize.set(pillWidthPx, pillHeightPx)
            outShadowTouchPoint.set(pillWidthPx / 2, pillHeightPx / 2)
        }
    }

    override fun onDrawShadow(canvas: Canvas) {
        if (useThumbnail && drawThumbnailShadow(canvas)) return
        drawFilePillShadow(canvas)
    }

    private fun drawThumbnailShadow(canvas: Canvas): Boolean {
        val source = previewBitmap ?: return false
        if (source.isRecycled) return false

        // Android's drag shadow Canvas can be software-backed, which refuses HARDWARE bitmaps.
        var tempCopy: Bitmap? = null
        val drawableBitmap = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && source.config == Bitmap.Config.HARDWARE) {
                source.copy(Bitmap.Config.ARGB_8888, false).also { tempCopy = it }
            } else {
                source
            }
        } catch (_: Throwable) {
            null
        } ?: return false

        return try {
            val size = thumbSizePx.toFloat()
            val radius = dp(16f)
            val rect = RectF(0f, 0f, size, size)
            val clipPath = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }

            val save = canvas.save()
            canvas.clipPath(clipPath)

            val scale = max(size / drawableBitmap.width, size / drawableBitmap.height)
            val dx = (size - drawableBitmap.width * scale) / 2f
            val dy = (size - drawableBitmap.height * scale) / 2f
            val matrix = Matrix().apply {
                setScale(scale, scale)
                postTranslate(dx, dy)
            }
            val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(drawableBitmap, matrix, bitmapPaint)
            canvas.restoreToCount(save)

            val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = dp(1.5f)
                color = Color.argb(95, 255, 255, 255)
            }
            val halfStroke = rimPaint.strokeWidth / 2f
            canvas.drawRoundRect(
                RectF(halfStroke, halfStroke, size - halfStroke, size - halfStroke),
                radius,
                radius,
                rimPaint,
            )
            true
        } catch (_: Throwable) {
            false
        } finally {
            tempCopy?.recycle()
        }
    }

    private fun drawFilePillShadow(canvas: Canvas) {
        val w = if (canvas.width > 0) canvas.width.toFloat() else pillWidthPx.toFloat()
        val h = if (canvas.height > 0) canvas.height.toFloat() else pillHeightPx.toFloat()
        val radius = dp(16f)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor("#EC141822")
        }
        canvas.drawRoundRect(RectF(0f, 0f, w, h), radius, radius, bgPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp(1.25f)
            color = Color.argb(72, 255, 255, 255)
        }
        val inset = borderPaint.strokeWidth / 2f
        canvas.drawRoundRect(RectF(inset, inset, w - inset, h - inset), radius, radius, borderPaint)

        // Leading icon tile
        val tileSize = dp(34f)
        val tileLeft = dp(10f)
        val tileTop = (h - tileSize) / 2f
        val tilePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(34, 255, 255, 255)
        }
        canvas.drawRoundRect(
            RectF(tileLeft, tileTop, tileLeft + tileSize, tileTop + tileSize),
            dp(10f),
            dp(10f),
            tilePaint,
        )

        ContextCompat.getDrawable(context, typeIcon)?.mutate()?.let { raw ->
            val wrapped = DrawableCompat.wrap(raw)
            DrawableCompat.setTint(wrapped, Color.parseColor("#F5F7FA"))
            val iconSize = dp(18f).roundToInt()
            val iconLeft = (tileLeft + (tileSize - iconSize) / 2f).roundToInt()
            val iconTop = (tileTop + (tileSize - iconSize) / 2f).roundToInt()
            wrapped.setBounds(iconLeft, iconTop, iconLeft + iconSize, iconTop + iconSize)
            wrapped.draw(canvas)
        }

        // Title + metadata lines
        val textLeft = tileLeft + tileSize + dp(10f)
        val maxTextW = (w - textLeft - dp(12f)).coerceAtLeast(dp(40f))
        val stem = label.substringBeforeLast('.').ifBlank { label }
        val ellipsizedTitle = TextUtils.ellipsize(stem, titlePaint, maxTextW, TextUtils.TruncateAt.END).toString()

        if (pillMeta.isNotEmpty()) {
            val ellipsizedMeta = TextUtils.ellipsize(pillMeta, metaPaint, maxTextW, TextUtils.TruncateAt.END).toString()
            val titleBaseline = h / 2f - dp(2.5f)
            val metaBaseline = h / 2f + dp(13f)
            canvas.drawText(ellipsizedTitle, textLeft, titleBaseline, titlePaint)
            canvas.drawText(ellipsizedMeta, textLeft, metaBaseline, metaPaint)
        } else {
            val fm = titlePaint.fontMetrics
            val baseline = h / 2f - (fm.ascent + fm.descent) / 2f
            canvas.drawText(ellipsizedTitle, textLeft, baseline, titlePaint)
        }
    }
}
