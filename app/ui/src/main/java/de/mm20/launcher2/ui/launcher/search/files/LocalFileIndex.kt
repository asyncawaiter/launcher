package de.mm20.launcher2.ui.launcher.search.files

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.UserManager
import android.provider.MediaStore
import android.provider.MediaStore.Files.FileColumns
import androidx.core.content.getSystemService
import de.mm20.launcher2.ui.launcher.search.command.RecentMediaItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The files the user touched last: screenshots, photos, PDFs, documents, downloads, APKs and
 * archives, newest first. Kept in memory so opening Search never waits on the media store; it is
 * read again when Search opens and what is held is older than [StaleMillis].
 */
object LocalFileIndex {

    const val StaleMillis = 30_000L
    private const val MaxFiles = 60

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _files = MutableStateFlow<List<RecentMediaItem>>(emptyList())
    val files: StateFlow<List<RecentMediaItem>> = _files.asStateFlow()

    @Volatile
    private var loadedAt = 0L

    @Volatile
    private var job: Job? = null

    /** Reads the media store again unless what is held is fresh. Returns at once. */
    fun refresh(context: Context, force: Boolean = false) {
        val now = SystemClock.elapsedRealtime()
        if (!force && loadedAt != 0L && now - loadedAt < StaleMillis) return
        if (job?.isActive == true) return
        val app = context.applicationContext
        job = scope.launch {
            val loaded = load(app) ?: return@launch
            _files.value = loaded
            loadedAt = SystemClock.elapsedRealtime()
        }
    }

    /** Null if storage cannot be read right now, so what is already held is kept. */
    private fun load(context: Context): List<RecentMediaItem>? {
        // Before the first unlock the media store is not there to ask.
        if (context.getSystemService<UserManager>()?.isUserUnlocked == false) return null

        val uri = MediaStore.Files.getContentUri("external")
        val hasRelativePath = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        val projection = buildList {
            add(FileColumns._ID)
            add(FileColumns.DISPLAY_NAME)
            add(FileColumns.MIME_TYPE)
            add(FileColumns.SIZE)
            add(FileColumns.DATE_MODIFIED)
            if (hasRelativePath) add(FileColumns.RELATIVE_PATH)
        }.toTypedArray()

        val kinds = buildList {
            add("${FileColumns.MIME_TYPE} LIKE 'image/%'")
            add("${FileColumns.MIME_TYPE} LIKE 'text/%'")
            add("${FileColumns.MIME_TYPE} LIKE 'application/vnd.%'")
            add("${FileColumns.MIME_TYPE} IN ('application/pdf', 'application/msword', 'application/zip', " +
                    "'application/x-7z-compressed', 'application/x-tar', 'application/gzip', 'application/rtf')")
            if (hasRelativePath) add("${FileColumns.RELATIVE_PATH} LIKE 'Download/%'")
        }
        val selection = "${FileColumns.SIZE} > 0 AND ${FileColumns.MIME_TYPE} IS NOT NULL AND (${kinds.joinToString(" OR ")})"

        return try {
            val items = ArrayList<RecentMediaItem>(MaxFiles)
            context.contentResolver.query(uri, projection, selection, null, "${FileColumns.DATE_MODIFIED} DESC")
                ?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(FileColumns._ID)
                    val nameCol = cursor.getColumnIndexOrThrow(FileColumns.DISPLAY_NAME)
                    val mimeCol = cursor.getColumnIndexOrThrow(FileColumns.MIME_TYPE)
                    val sizeCol = cursor.getColumnIndexOrThrow(FileColumns.SIZE)
                    val dateCol = cursor.getColumnIndexOrThrow(FileColumns.DATE_MODIFIED)
                    val pathCol = if (hasRelativePath) cursor.getColumnIndex(FileColumns.RELATIVE_PATH) else -1

                    while (cursor.moveToNext() && items.size < MaxFiles) {
                        val id = cursor.getLong(idCol)
                        val name = cursor.getString(nameCol) ?: continue
                        val mime = cursor.getString(mimeCol) ?: continue
                        val path = if (pathCol >= 0) cursor.getString(pathCol).orEmpty() else ""
                        if (isRecentNoise(name, mime, path)) continue
                        items += RecentMediaItem(
                            id = id,
                            name = name,
                            mimeType = mime,
                            sizeBytes = cursor.getLong(sizeCol),
                            dateModifiedSec = cursor.getLong(dateCol),
                            contentUri = if (mime.startsWith("image/")) {
                                ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                            } else {
                                ContentUris.withAppendedId(uri, id)
                            },
                            folderHint = path.trimEnd('/').substringAfterLast('/').ifBlank { "Files" },
                        )
                    }
                }
            items
        } catch (_: Exception) {
            // No storage permission yet, or the media store is busy. The lens says so itself.
            null
        }
    }

    /** Keeps APKs, encrypted app backups, databases, trashed and temp files out of the recent strip. */
    private fun isRecentNoise(name: String, mime: String, relativePath: String): Boolean {
        val lower = name.lowercase()
        if (lower.isEmpty() || lower.startsWith(".") || lower.startsWith("msgstore") || lower.startsWith("wa.db")) {
            return true
        }
        val ext = lower.substringAfterLast('.', "")
        if (
            ext == "apk" ||
            mime == "application/vnd.android.package-archive" ||
            ext.startsWith("crypt") ||
            ext.startsWith("thumbdata") ||
            ext in JunkExtensions
        ) {
            return true
        }
        val normPath = "/" + relativePath.lowercase().replace('\\', '/').trim('/') + "/"
        return JunkPaths.any { normPath.contains(it) }
    }

    private val JunkExtensions = setOf(
        "db", "db-wal", "db-shm", "db-journal", "sqlite", "nomedia", "tmp", "temp", "bak", "exo", "log", "cache", "part", "crdownload",
    )

    private val JunkPaths = listOf(
        "/whatsapp/databases/",
        "/whatsapp/backups/",
        "/android/data/",
        "/android/obb/",
        "/.thumbnails/",
        "/cache/",
    )
}
