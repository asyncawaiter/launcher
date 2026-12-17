package de.mm20.launcher2.files

import de.mm20.launcher2.files.providers.LocalFileQuery

/** How far a file found for a query may travel. */
enum class FileReach {
    /** Not a result. */
    None,

    /** A result only when files are what is being searched. */
    FilesOnly,

    /** A result in every search. */
    Everywhere,
}

/**
 * Why a file is a result for a query.
 *
 * @param byName true if the words of a name a person chose match the query.
 * @param byType true if the query asks for this kind of file: `pdf`, `screenshot`, `mp4`.
 */
data class FileVerdict(
    val reach: FileReach,
    val byName: Boolean,
    val byType: Boolean,
) {
    companion object {
        val None = FileVerdict(FileReach.None, byName = false, byType = false)
    }
}

/**
 * Decides whether a local file is a result for a query. File search and the ranking of its
 * results both ask here, so they never disagree.
 */
object FileMatching {

    /**
     * A file a person named is found where the words of its name start. A file with a name a
     * program made (`IMG_20261217_085300.jpg`, `dad2167b-d1fe-….pdf`), or one a chat app saved,
     * is found only when files are being searched. Asking for a kind of file (`pdf`,
     * `screenshot`) finds every file of that kind that is not chat media.
     */
    fun evaluate(query: String, name: String, path: String, mimeType: String?): FileVerdict {
        val parsed = LocalFileQuery.parse(query) ?: return FileVerdict.None
        return parsed.verdict(name, mimeType, path)
    }
}
