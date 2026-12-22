package de.mm20.launcher2.ui.launcher.search.files

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.os.UserManager
import android.provider.MediaStore
import android.provider.MediaStore.Files.FileColumns
import androidx.core.content.getSystemService
import de.mm20.launcher2.files.LocalFileFilter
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
 * The files the user touched last: screenshots, photos, PDFs, documents, downloads and archives,
 * newest first. Installers and junk are left out by [LocalFileFilter]. Kept in memory so opening Search never waits on the media store; it is
 * read again when Search opens and what is held is older than [StaleMillis].
 */
object LocalFileIndex {

    const val StaleMillis = 30_000L
    private const val MaxFiles = 60
    private const val MaxPerBucket = 20
    private const val MaxCursorScan = 300

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _files = MutableStateFlow<List<RecentMediaItem>>(emptyList())
    val files: StateFlow<List<RecentMediaItem>> = _files.asStateFlow()

    @Volatile
    private var loadedAt = 0L

    @Volatile
    private var job: Job? = null

    /** Drops a deleted/trashed item immediately so the UI updates without waiting for a rescan. */
    fun remove(id: Long) {
        _files.value = _files.value.filterNot { it.id == id }
        loadedAt = 0L
    }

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
            // Deprecated as a way to open a file, still the surest way to know where one is.
            add(FileColumns.DATA)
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
        val activeOnly = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            " AND ${MediaStore.MediaColumns.IS_TRASHED} = 0 AND ${MediaStore.MediaColumns.IS_PENDING} = 0"
        } else {
            ""
        }
        val selection = "${FileColumns.SIZE} > 0 AND ${FileColumns.MIME_TYPE} IS NOT NULL$activeOnly AND (${kinds.joinToString(" OR ")})"

        return try {
            val storageRoot = Environment.getExternalStorageDirectory().absolutePath
            val items = ArrayList<RecentMediaItem>(MaxFiles)
            context.contentResolver.query(uri, projection, selection, null, "${FileColumns.DATE_MODIFIED} DESC")
                ?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(FileColumns._ID)
                    val nameCol = cursor.getColumnIndexOrThrow(FileColumns.DISPLAY_NAME)
                    val mimeCol = cursor.getColumnIndexOrThrow(FileColumns.MIME_TYPE)
                    val sizeCol = cursor.getColumnIndexOrThrow(FileColumns.SIZE)
                    val dateCol = cursor.getColumnIndexOrThrow(FileColumns.DATE_MODIFIED)
                    val dataCol = cursor.getColumnIndex(FileColumns.DATA)
                    val pathCol = if (hasRelativePath) cursor.getColumnIndex(FileColumns.RELATIVE_PATH) else -1

                    var screenshotsCount = 0
                    var imagesCount = 0
                    var filesCount = 0
                    var scanned = 0
                    while (cursor.moveToNext() && items.size < MaxFiles && scanned < MaxCursorScan) {
                        scanned++
                        val id = cursor.getLong(idCol)
                        val name = cursor.getString(nameCol) ?: continue
                        val mime = cursor.getString(mimeCol) ?: continue
                        val data = if (dataCol >= 0) cursor.getString(dataCol) else null
                        val path = if (pathCol >= 0) cursor.getString(pathCol).orEmpty() else ""
                        if (LocalFileFilter.isForeignUserStorage(data, storageRoot)) continue
                        val filterPath = data?.takeIf { it.isNotBlank() } ?: path
                        if (!LocalFileFilter.isRecentFile(name, mime, filterPath)) continue
                        val resolvedPath = FileClipboard.localPath(
                            data = data,
                            storageRoot = storageRoot,
                            relativePath = path,
                            name = name,
                        )
                        // Drop stale MediaStore entries whose underlying file was already removed
                        // whenever we have direct filesystem visibility (all-files access or API < 30).
                        val canVerifyOnDisk = Build.VERSION.SDK_INT < Build.VERSION_CODES.R ||
                            Environment.isExternalStorageManager()
                        if (canVerifyOnDisk && !data.isNullOrBlank() && resolvedPath == null) continue
                        val item = RecentMediaItem(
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
                            filePath = resolvedPath,
                        )
                        val keep = when {
                            item.isScreenshot -> (screenshotsCount < MaxPerBucket).also { if (it) screenshotsCount++ }
                            item.isImage -> (imagesCount < MaxPerBucket).also { if (it) imagesCount++ }
                            else -> (filesCount < MaxPerBucket).also { if (it) filesCount++ }
                        }
                        if (keep) items += item
                        if (screenshotsCount >= MaxPerBucket && imagesCount >= MaxPerBucket && filesCount >= MaxPerBucket) {
                            break
                        }
                    }
                }
            items
        } catch (_: Exception) {
            // No storage permission yet, or the media store is busy. The lens says so itself.
            null
        }
    }
}
