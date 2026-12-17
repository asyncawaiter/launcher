package de.mm20.launcher2.files

/**
 * Reads what a file's name and folder say about it: whether a person named it or a program did,
 * whether it is something a chat app saved, and which words a search can find it by.
 */
object FileNames {

    private val uuid = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")

    /** Names cameras, screen capture and chat apps give: a known word, then a number. */
    private val stampedPrefix = Regex(
        "^(img|vid|pxl|mvimg|dsc|dscn|dscf|dcim|pano|burst|scan|aud|ptt|stk|rec|record|recording|svid|" +
                "screenshot|screen[-_ ]?shot|screen[-_ ]?recording|screenrecorder|screenrecord|" +
                "signal|snapchat|fb[-_ ]?img|received|whatsapp (image|video|audio|ptt)|telegram|" +
                "video|photo|image|voice|audio)[-_ ]?\\d"
    )

    /** Words a program puts in a name. They say what made the file, not what it is. */
    private val stampWords = setOf(
        "img", "vid", "pxl", "mvimg", "dsc", "dscn", "dscf", "dcim", "pano", "burst", "aud", "ptt",
        "stk", "rec", "svid", "screenshot", "wa", "jpg", "jpeg", "png", "mp4", "copy", "edited",
    )

    private val letters = Regex("\\p{L}+")
    private val digits = Regex("\\d+")
    private val nonWord = Regex("[^\\p{L}\\p{N}]+")

    private const val MinHashLength = 16
    private const val MinRandomLength = 20
    private const val MinHumanWord = 3
    private const val MinDigitRun = 4

    /** Folders a chat app fills with what was sent and received. Matched against whole folder names. */
    private val chatFolders = setOf("telegram", "private", "sent", "signal", "messenger", ".statuses")
    private val chatFolderPrefixes = listOf("whatsapp ", "telegram ")

    /** Folders under a chat app's name that hold real documents, which people do search for. */
    private val chatDocumentFolders = setOf("whatsapp documents", "telegram documents")

    /** The name without its extension. */
    fun stem(name: String): String {
        val trimmed = name.trim()
        val dot = trimmed.lastIndexOf('.')
        return if (dot > 0 && trimmed.length - dot <= MaxExtensionLength + 1) trimmed.substring(0, dot) else trimmed
    }

    /** The extension, lower case and without its dot, or empty. */
    fun extension(name: String): String {
        val trimmed = name.trim()
        val dot = trimmed.lastIndexOf('.')
        return if (dot > 0 && trimmed.length - dot <= MaxExtensionLength + 1) {
            trimmed.substring(dot + 1).lowercase()
        } else {
            ""
        }
    }

    /**
     * True for a name no person chose: an id (`dad2167b-d1fe-4494-…`), a hash, a camera or
     * screenshot stamp (`IMG_20261217_085300`, `PXL_…`, `Screenshot_…`), or nothing but a number.
     *
     * Whatever letters such a name holds are there by accident, so typing them is never a search
     * for the file. A name that also holds a word of its own (`invoice_20261217`) is a person's.
     */
    fun isMachineGenerated(name: String): Boolean {
        val stem = stem(name).lowercase()
        if (stem.isEmpty()) return false
        if (uuid.containsMatchIn(stem)) return true
        if (stampedPrefix.containsMatchIn(stem)) return true

        for (token in stem.split(nonWord)) {
            if (token.length >= MinHashLength && token.all { it in '0'..'9' || it in 'a'..'f' } &&
                token.any { it.isDigit() } && token.any { it.isLetter() }
            ) {
                return true
            }
            if (token.length >= MinRandomLength && token.count { it.isDigit() } >= 2 && token.any { it.isLetter() }) {
                return true
            }
        }

        val hasHumanWord = letters.findAll(stem).any { it.value.length >= MinHumanWord && it.value !in stampWords }
        val longestNumber = digits.findAll(stem).maxOfOrNull { it.value.length } ?: 0
        return !hasHumanWord && longestNumber >= MinDigitRun
    }

    /**
     * True for a file in a folder a chat app keeps what it sent and received in: `WhatsApp
     * Images`, `WhatsApp Video`, `Telegram`, `Private`, `Sent`. Such files are found by looking
     * through files, not by typing a word that happens to be in one of their names.
     *
     * @param path the file's full path, or the folder it is in. Either works.
     */
    fun isChatMedia(path: String): Boolean {
        val folders = path.lowercase().replace('\\', '/').split('/').filter { it.isNotBlank() }
        return folders.any { folder ->
            folder !in chatDocumentFolders &&
                    (folder in chatFolders || chatFolderPrefixes.any { folder.startsWith(it) })
        }
    }

    /**
     * Where the words of [name] start: after a space or punctuation, at a capital after a small
     * letter, and where letters and digits meet.
     */
    private fun tokenStarts(name: String): List<Int> {
        val starts = ArrayList<Int>()
        var previous = ' '
        for (i in name.indices) {
            val c = name[i]
            if (c.isLetterOrDigit()) {
                val begins = !previous.isLetterOrDigit() ||
                        (previous.isLowerCase() && c.isUpperCase()) ||
                        (previous.isLetter() != c.isLetter())
                if (begins) starts += i
            }
            previous = c
        }
        return starts
    }

    /** The words of [name], lower case: split at spaces and punctuation, capitals and numbers. */
    fun tokens(name: String): List<String> {
        val starts = tokenStarts(name)
        return starts.mapIndexed { index, start ->
            val limit = starts.getOrElse(index + 1) { name.length }
            var end = start
            while (end < limit && name[end].isLetterOrDigit()) end++
            name.substring(start, end).lowercase()
        }
    }

    /**
     * True if every one of [words] is written in [name] from the start of one of its words, in
     * any order. `inv` finds `Q3 Invoice.pdf`, and so do `q3` and `q3 inv`; `voice` does not.
     */
    fun matchesTokenStarts(name: String, words: List<String>): Boolean {
        if (words.isEmpty()) return true
        val starts = tokenStarts(name)
        return words.all { word ->
            word.isNotEmpty() && starts.any { name.regionMatches(it, word, 0, word.length, ignoreCase = true) }
        }
    }

    /**
     * Where a file is from, in a word or two: the app or the kind of folder if that says more
     * than the folder's own name, and the folder's name otherwise.
     */
    fun sourceLabel(path: String?): String? {
        if (path.isNullOrBlank()) return null
        val folders = path.replace('\\', '/').split('/').filter { it.isNotBlank() }.dropLast(1)
        if (folders.isEmpty()) return null
        val lower = folders.map { it.lowercase() }
        return when {
            lower.any { it == "whatsapp" || it.startsWith("whatsapp ") || it == "com.whatsapp" } -> "WhatsApp"
            lower.any { it == "telegram" || it.startsWith("telegram ") } -> "Telegram"
            lower.any { it == "signal" } -> "Signal"
            lower.any { it.contains("screenshot") } -> "Screenshots"
            lower.any { it.contains("screen record") || it.contains("screenrecord") } -> "Screen recordings"
            lower.last() == "camera" -> "Camera"
            lower.last() == "download" || lower.last() == "downloads" -> "Downloads"
            else -> folders.last()
        }
    }

    private const val MaxExtensionLength = 8
}
