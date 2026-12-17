package de.mm20.launcher2.ui.launcher.search.rank

import de.mm20.launcher2.files.FileMatching
import de.mm20.launcher2.files.FileReach
import de.mm20.launcher2.ui.launcher.search.lens.ResultKind

/**
 * How a file on the device stands as a result for a query.
 *
 * The file search is the one judge of that, here exactly as it was when it found the file, so
 * ranking and the list of files never disagree. Ranking is only told what was decided.
 *
 * @param named ranking may read the file's name. False for the name of a file found by the
 * letters that happen to be in it (`dad` in `dad2167b-d1fe-….pdf`): those letters start a "word"
 * of the name, and still nobody typed them to find it.
 * @param vouched the query names the file by the words of its name or asks for its kind.
 * @param guessed the file is a result for someone looking through files, and a guess at best.
 * @param filesOnly the file is left out of every search but one of files: what a chat app saved,
 * and what a program named.
 */
data class FileStanding(
    val named: Boolean,
    val vouched: Boolean,
    val guessed: Boolean,
    val filesOnly: Boolean,
) {
    /** The file as ranking sees it. */
    fun candidate(id: String, label: String, keywords: List<String>, usage: Double, modified: Long?) = RankCandidate(
        id = id,
        kind = ResultKind.File,
        label = if (named) label else "",
        keywords = keywords,
        usage = usage,
        timestamp = modified,
        matchedByProvider = guessed,
        vouched = vouched,
    )

    companion object {
        fun of(query: String, name: String, path: String, mimeType: String?): FileStanding {
            val verdict = FileMatching.evaluate(query, name, path, mimeType)
            val vouched = verdict.byName || verdict.byType
            return FileStanding(
                named = vouched,
                vouched = vouched,
                guessed = !vouched && verdict.reach != FileReach.None,
                filesOnly = verdict.reach == FileReach.FilesOnly,
            )
        }
    }
}
