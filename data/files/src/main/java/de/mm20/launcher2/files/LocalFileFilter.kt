package de.mm20.launcher2.files

/**
 * Decides which local files are worth showing at all. Used by file search and by the recent files
 * strip, so the two never disagree about what is junk.
 */
object LocalFileFilter {

    private val junkExtensions = setOf(
        "db", "db-wal", "db-shm", "db-journal", "sqlite", "sqlite-wal", "sqlite-shm",
        "nomedia", "tmp", "temp", "bak", "exo", "log", "cache", "part", "crdownload",
    )

    /** Extensions that are junk whatever follows them: `crypt12`, `crypt14`, `thumbdata3`... */
    private val junkExtensionPrefixes = listOf("crypt", "thumbdata")

    private val junkNamePrefixes = listOf(".", "msgstore", "wa.db")

    private val junkPathSegments = listOf(
        "/whatsapp/databases/",
        "/whatsapp/backups/",
        "/android/data/",
        "/android/obb/",
        "/.thumbnails/",
        "/cache/",
    )

    private const val ApkMimeType = "application/vnd.android.package-archive"

    /**
     * True for files no one searches for: encrypted app backups, databases and their journals,
     * hidden, trashed, temporary and half-downloaded files, and anything inside an app's private
     * or cache folders.
     *
     * @param path the file's full path, or the folder it is in relative to storage. Either works,
     * with or without the file name at the end.
     */
    fun isJunkFile(name: String, path: String): Boolean {
        val lowerName = name.trim().lowercase()
        if (lowerName.isEmpty() || junkNamePrefixes.any { lowerName.startsWith(it) }) return true

        val extension = lowerName.substringAfterLast('.', "")
        if (extension in junkExtensions || junkExtensionPrefixes.any { extension.startsWith(it) }) return true

        val lowerPath = "/" + path.lowercase().replace('\\', '/').trim('/') + "/"
        if (junkPathSegments.any { lowerPath.contains(it) }) return true

        // Any hidden / dot-prefixed directory segment (e.g. Samsung's `Android/.Trash/.../.!%#@$/`,
        // `DCIM/.thumbnails/`, `WhatsApp/Media/.Statuses/`). Normal package dirs like `com.whatsapp`
        // have dots in the middle, not at the start.
        val segments = lowerPath.split('/')
        for (segment in segments) {
            if (segment.startsWith('.')) return true
        }
        return false
    }

    /**
     * True when [dataPath] belongs to a different Android user profile's emulated storage (for
     * example Samsung Dual Messenger `/storage/emulated/95/...` leaking into User 0's MediaStore
     * query when [storageRoot] is `/storage/emulated/0`).
     */
    fun isForeignUserStorage(dataPath: String?, storageRoot: String): Boolean {
        val normalizedData = dataPath?.trim()?.replace('\\', '/') ?: return false
        if (!normalizedData.startsWith("/storage/emulated/", ignoreCase = true)) return false
        val normalizedRoot = storageRoot.trim().replace('\\', '/').trimEnd('/') + "/"
        return !normalizedData.startsWith(normalizedRoot, ignoreCase = true)
    }

    /**
     * True for files that belong in the strip of recent screenshots and files. Installers are left
     * out as well as junk: a sideloaded APK is found by searching for it, not by having been
     * downloaded last.
     */
    fun isRecentFile(name: String, mimeType: String?, path: String): Boolean {
        if (isJunkFile(name, path)) return false
        if (mimeType == ApkMimeType || name.trim().lowercase().endsWith(".apk")) return false
        return true
    }
}
