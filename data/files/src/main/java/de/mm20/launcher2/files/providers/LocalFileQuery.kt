package de.mm20.launcher2.files.providers

import de.mm20.launcher2.files.FileNames
import de.mm20.launcher2.files.FileReach
import de.mm20.launcher2.files.FileVerdict
import de.mm20.launcher2.files.LocalFileFilter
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
 * @param words every word of the query, lower case. A file a person named matches if each of them
 * starts a word of its name.
 * @param type the kind of file the query names, if one of its words is a type keyword.
 * @param typeWords [words] without the type keyword: what the name must hold when the keyword
 * is read as a type rather than as part of the name. Empty for a query that is only a keyword,
 * such as `pdf`, which then means the most recent files of that type.
 */
internal data class LocalFileQuery(
    val words: List<String>,
    val type: FileType?,
    val typeWords: List<String>,
) {
    /** True if a file with this name and type is a result for the query, either way of reading it. */
    fun matches(name: String, mimeType: String?, path: String): Boolean =
        verdict(name, mimeType, path).reach != FileReach.None

    /**
     * Whether the file is a result for the query, how it was found, and how far the result may
     * travel: into every search, or only into a search of files.
     */
    fun verdict(name: String, mimeType: String?, path: String): FileVerdict {
        if (LocalFileFilter.isJunkFile(name, path)) return FileVerdict.None
        val machine = FileNames.isMachineGenerated(name)
        val named = holds(name, machine, words)
        val typed = isTyped(name, machine, mimeType, path)
        return when {
            !named && !typed -> FileVerdict.None
            // What a chat app saved is looked through, never stumbled on.
            FileNames.isChatMedia(path) -> FileVerdict(FileReach.FilesOnly, byName = named && !machine, byType = typed)
            typed -> FileVerdict(FileReach.Everywhere, byName = named && !machine, byType = true)
            // The letters of a name no person chose are in it by accident.
            machine -> FileVerdict(FileReach.FilesOnly, byName = false, byType = false)
            else -> FileVerdict(FileReach.Everywhere, byName = true, byType = false)
        }
    }

    /** True if the query asks for this kind of file, by a type keyword or by its extension. */
    private fun isTyped(name: String, machine: Boolean, mimeType: String?, path: String): Boolean {
        if (type != null && isType(type, mimeType, path) && holdsBeside(name, machine, typeWords)) return true
        val extension = FileNames.extension(name)
        return extension.isNotEmpty() && extension in words && holdsBeside(name, machine, words - extension)
    }

    /**
     * The words typed beside a type are a search of names like any other: a name a program made
     * answers to its type alone (`pdf`), never to the letters that happen to be in it (`dad pdf`).
     */
    private fun holdsBeside(name: String, machine: Boolean, rest: List<String>): Boolean =
        rest.isEmpty() || (!machine && FileNames.matchesTokenStarts(name, rest))

    /**
     * A name a person chose is matched where its words start. A name a program made has no words,
     * so it is matched anywhere, and the result is kept out of every search but one of files.
     */
    private fun holds(name: String, machine: Boolean, words: List<String>): Boolean {
        if (!machine) return FileNames.matchesTokenStarts(name, words)
        val lower = name.lowercase()
        return words.all { lower.contains(it) }
    }

    /**
     * Orders results: how well the name matches first, then how recently the file changed. A file
     * found only by its type is ranked on recency alone, and one found by an accident of its
     * name comes after every file found by its words.
     */
    fun score(name: String, modifiedMillis: Long, nowMillis: Long): Float {
        val lower = name.lowercase()
        val stem = lower.substringBeforeLast('.')
        val machine = FileNames.isMachineGenerated(name)
        val named = holds(name, machine, words)
        val needle = (if (named) words else typeWords).joinToString(" ")
        val quality = when {
            needle.isEmpty() -> 0f
            machine -> 0.2f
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
