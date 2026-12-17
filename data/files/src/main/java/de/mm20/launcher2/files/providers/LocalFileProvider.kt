package de.mm20.launcher2.files.providers

import android.content.Context
import android.provider.MediaStore
import androidx.core.database.getStringOrNull
import de.mm20.launcher2.ktx.LikeEscapeSupport
import de.mm20.launcher2.permissions.PermissionGroup
import de.mm20.launcher2.permissions.PermissionsManager
import de.mm20.launcher2.search.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class LocalFileProvider(
    private val context: Context,
    private val permissionsManager: PermissionsManager
) : FileProvider {

    /**
     * Finds files whose name contains every word of the query, anywhere in the name, or that are
     * of the type the query names (`pdf`, `ss`, `apk`...). The newest [CandidatePool] matches are
     * read, then ordered by how well the name matches and how recent the file is.
     */
    override suspend fun search(query: String, allowNetwork: Boolean): List<File> = withContext(Dispatchers.IO) {
        if (!permissionsManager.checkPermissionOnce(PermissionGroup.ExternalStorage)) {
            return@withContext emptyList()
        }
        val fileQuery = LocalFileQuery.parse(query) ?: return@withContext emptyList()

        val uri = MediaStore.Files.getContentUri("external").buildUpon()
            .appendQueryParameter("limit", CandidatePool.toString()).build()
        val projection = arrayOf(
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.SIZE,
            MediaStore.Files.FileColumns.DATA,
            MediaStore.Files.FileColumns.MIME_TYPE,
            MediaStore.Files.FileColumns.DATE_MODIFIED,
        )
        val sort = "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"

        // Some vendor providers reject ESCAPE or match nothing with it; then the plain form runs.
        val cursor = likeSupport.cursor { escape ->
            val (selection, selectionArgs) = selectionFor(fileQuery, escape)
            context.contentResolver.query(uri, projection, selection, selectionArgs, sort)
        } ?: return@withContext emptyList()

        val now = System.currentTimeMillis()
        val candidates = mutableListOf<Candidate>()
        cursor.use {
            while (cursor.moveToNext() && candidates.size < CandidatePool) {
                val path = cursor.getStringOrNull(3) ?: continue
                val name = cursor.getStringOrNull(0) ?: path.substringAfterLast('/')
                val storedMimeType = cursor.getStringOrNull(4)
                // The selection is a little wider than the query, to stay simple SQL.
                if (!fileQuery.matches(name, storedMimeType, path)) continue
                val modified = cursor.getLong(5) * 1000L
                candidates += Candidate(
                    id = cursor.getLong(1),
                    path = path,
                    size = cursor.getLong(2),
                    storedMimeType = storedMimeType,
                    modified = modified,
                    score = fileQuery.score(name, modified, now),
                )
            }
        }

        // Only the files that will be shown are checked on disk and have their metadata read.
        val results = mutableListOf<LocalFile>()
        for (candidate in candidates.sortedByDescending { it.score }) {
            if (results.size >= MaxResults) break
            val file = java.io.File(candidate.path)
            if (!file.exists()) continue
            val directory = file.isDirectory
            val mimeType = candidate.storedMimeType.takeIf { it != "application/octet-stream" }
                ?: if (directory) "resource/folder"
                else LocalFile.getMimetypeByFileExtension(candidate.path.substringAfterLast('.'))
            results += LocalFile(
                path = candidate.path,
                mimeType = mimeType,
                size = candidate.size,
                isDirectory = directory,
                id = candidate.id,
                metaData = LocalFile.getMetaData(context, mimeType, candidate.path),
                dateModified = candidate.modified,
            )
        }
        return@withContext results
    }

    /**
     * The name must contain every word, or, when the query names a type, be of that type and
     * contain the other words.
     */
    private fun selectionFor(query: LocalFileQuery, escape: Boolean): Pair<String, Array<String>> {
        val name = MediaStore.Files.FileColumns.DISPLAY_NAME
        val args = mutableListOf<String>()

        fun allWords(words: List<String>): String {
            if (words.isEmpty()) return "1"
            return words.joinToString(" AND ") {
                args += LikeEscapeSupport.contains(it, escape)
                "$name ${LikeEscapeSupport.like(escape)}"
            }
        }

        val byName = allWords(query.words)
        val type = query.type ?: return "($byName)" to args.toTypedArray()

        val mime = MediaStore.Files.FileColumns.MIME_TYPE
        val data = MediaStore.Files.FileColumns.DATA
        fun mimeLike(pattern: String): String {
            args += pattern
            return "$mime LIKE ?"
        }

        fun pathLike(pattern: String): String {
            args += pattern
            return "$data LIKE ?"
        }

        val ofType = when (type) {
            FileType.Pdf -> "(${mimeLike("application/pdf")} OR ${pathLike("%.pdf")})"
            FileType.Image -> mimeLike("image/%")
            FileType.Screenshot -> "(${mimeLike("image/%")} AND ${pathLike("%screenshot%")})"
            // Narrowed to real documents by LocalFileQuery.matches.
            FileType.Document -> "($mime IS NULL OR ${mimeLike("application/%")} OR ${mimeLike("text/%")})"
            FileType.Apk -> "(${mimeLike("application/vnd.android.package-archive")} OR ${pathLike("%.apk")})"
            FileType.Archive -> "($mime IS NULL OR ${mimeLike("application/%")})"
            FileType.Video -> mimeLike("video/%")
            FileType.Audio -> mimeLike("audio/%")
        }
        val byType = "($ofType AND ${allWords(query.typeWords)})"
        return "($byName OR $byType)" to args.toTypedArray()
    }

    private class Candidate(
        val id: Long,
        val path: String,
        val size: Long,
        val storedMimeType: String?,
        val modified: Long,
        val score: Float,
    )

    private companion object {
        /** How many of the newest matches are considered. */
        const val CandidatePool = 80

        const val MaxResults = 12

        val likeSupport = LikeEscapeSupport()
    }
}
