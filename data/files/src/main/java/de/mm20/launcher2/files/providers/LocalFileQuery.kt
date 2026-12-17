package de.mm20.launcher2.files.providers

import kotlin.math.exp

/** A kind of file that can be asked for by a short word in the query, such as `pdf` or `ss`. */
internal enum class FileType(val keywords: Set<String>) {
    Pdf(setOf("pdf")),
    Image(setOf("img", "image", "images", "photo", "photos", "pic", "pics")),
    Screenshot(setOf("ss", "screenshot", "screenshots")),
    Document(setOf("doc", "docs", "document", "documents")),
    Apk(setOf("apk", "apks")),
    Archive(setOf("zip", "archive", "archives")),
    Video(setOf("vid", "video", "videos")),
    Audio(setOf("audio", "music", "song", "songs"));

    companion object {
        fun byKeyword(word: String): FileType? = entries.firstOrNull { word in it.keywords }
    }
}

/**
 * A search for local files.
 *
 * @param words every word of the query, lower case. A file whose name contains all of them matches.
 * @param type the kind of file the query names, if one of its words is a type keyword.
 * @param typeWords [words] without the type keyword: what the name must contain when the keyword
 * is read as a type rather than as part of the name. Empty for a query that is only a keyword,
 * such as `pdf`, which then means the most recent files of that type.
 */
internal data class LocalFileQuery(
    val words: List<String>,
    val type: FileType?,
    val typeWords: List<String>,
) {
    /** True if a file with this name and type is a result for the query, either way of reading it. */
    fun matches(name: String, mimeType: String?, path: String): Boolean {
        if (isJunkFile(name, path)) return false
        val lower = name.lowercase()
        if (words.all { lower.contains(it) }) return true
        return type != null && isType(type, mimeType, path) && typeWords.all { lower.contains(it) }
    }

    /**
     * Orders results: how well the name matches first, then how recently the file changed. A file
     * found only by its type is ranked on recency alone.
     */
    fun score(name: String, modifiedMillis: Long, nowMillis: Long): Float {
        val lower = name.lowercase()
        val stem = lower.substringBeforeLast('.')
        val named = words.all { lower.contains(it) }
        val needle = (if (named) words else typeWords).joinToString(" ")
        val quality = when {
            needle.isEmpty() -> 0f
            stem == needle || lower == needle -> 1f
            lower.startsWith(needle) -> 0.85f
            Regex("(^|[^\\p{L}\\p{N}])" + Regex.escape(needle)).containsMatchIn(lower) -> 0.7f
            lower.contains(needle) -> 0.55f
            // Every word is there, but not together or not in this order.
            else -> 0.4f
        }
        val days = ((nowMillis - modifiedMillis).coerceAtLeast(0L)) / DayMillis
        return quality + RecencyWeight * exp(-days / RecencyDays).toFloat()
    }

    companion object {
        private const val DayMillis = 24 * 60 * 60 * 1000.0
        private const val RecencyDays = 30.0
        /** Less than the gap between two match qualities, so recency only orders equal matches. */
        private const val RecencyWeight = 0.12f

        private val archiveExtensions = setOf("zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz")
        private val documentExtensions = setOf("doc", "docx", "odt", "rtf", "txt", "md", "pages")
        private val junkExtensions = setOf(
            "db", "db-wal", "db-shm", "db-journal", "sqlite", "sqlite-wal", "sqlite-shm",
            "nomedia", "tmp", "temp", "bak", "exo", "log", "cache", "part", "crdownload",
        )
        private val junkPathSegments = listOf(
            "/whatsapp/databases/",
            "/whatsapp/backups/",
            "/android/data/",
            "/android/obb/",
            "/.thumbnails/",
            "/cache/",
        )

        /** Excludes encrypted app backups (.crypt14), database blobs, trashed/temp/cache files. */
        fun isJunkFile(name: String, path: String): Boolean {
            val lowerName = name.lowercase()
            if (lowerName.isEmpty() || lowerName.startsWith(".") || lowerName.startsWith("msgstore") || lowerName.startsWith("wa.db")) {
                return true
            }
            val ext = lowerName.substringAfterLast('.', "")
            if (ext.startsWith("crypt") || ext.startsWith("thumbdata") || ext in junkExtensions) {
                return true
            }
            val lowerPath = "/" + path.lowercase().replace('\\', '/').trim('/') + "/"
            if (junkPathSegments.any { lowerPath.contains(it) }) return true
            return false
        }

        /** Reads [query], or returns null if it is too short to search for. */
        fun parse(query: String): LocalFileQuery? {
            val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (words.isEmpty() || words.sumOf { it.length } < 2) return null
            val keyword = words.firstOrNull { FileType.byKeyword(it) != null }
            return LocalFileQuery(
                words = words,
                type = keyword?.let { FileType.byKeyword(it) },
                typeWords = if (keyword == null) words else words - keyword,
            )
        }

        fun isType(type: FileType, mimeType: String?, path: String): Boolean {
            val mime = mimeType.orEmpty().lowercase()
            val lowerPath = path.lowercase()
            val extension = lowerPath.substringAfterLast('.', "")
            return when (type) {
                FileType.Pdf -> mime == "application/pdf" || extension == "pdf"
                FileType.Image -> mime.startsWith("image/")
                FileType.Screenshot -> mime.startsWith("image/") && lowerPath.contains("screenshot")
                FileType.Document -> extension in documentExtensions ||
                        mime == "application/msword" ||
                        mime.startsWith("application/vnd.openxmlformats-officedocument.wordprocessingml") ||
                        mime == "application/vnd.oasis.opendocument.text"

                FileType.Apk -> mime == "application/vnd.android.package-archive" || extension == "apk"
                FileType.Archive -> extension in archiveExtensions
                FileType.Video -> mime.startsWith("video/")
                FileType.Audio -> mime.startsWith("audio/")
            }
        }
    }
}
