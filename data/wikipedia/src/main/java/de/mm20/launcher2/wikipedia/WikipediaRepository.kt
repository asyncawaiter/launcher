package de.mm20.launcher2.wikipedia

import android.content.Context
import de.mm20.launcher2.crashreporter.CrashReporter
import de.mm20.launcher2.preferences.search.WikipediaSearchSettings
import de.mm20.launcher2.search.Article
import de.mm20.launcher2.search.SearchableRepository
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combineTransform
import kotlinx.coroutines.flow.flowOf


internal class WikipediaRepository(
    private val context: Context,
    private val settings: WikipediaSearchSettings,
) : SearchableRepository<Article> {

    private val wikipediaApi = WikipediaApi(context, null)

    override fun search(query: String, allowNetwork: Boolean): Flow<ImmutableList<Wikipedia>> {
        val trimmed = query.trim()
        if (trimmed.length < 2 || !allowNetwork) return flowOf(persistentListOf())

        return combineTransform(settings.enabled, settings.customUrl) { enabled, url ->
            emit(persistentListOf())

            if (!enabled || trimmed.isBlank()) return@combineTransform

            val baseUrl =
                url.takeIf { !it.isNullOrBlank() } ?: context.getString(R.string.wikipedia_url)

            val results = queryWikipedia(baseUrl, trimmed)
            if (results.isNotEmpty()) {
                emit(results.toImmutableList())
            }
        }

    }

    private suspend fun queryWikipedia(baseUrl: String, query: String): List<Wikipedia> {

        val result = try {
            val imageWidth = context.resources.displayMetrics.widthPixels / 2
            wikipediaApi.search(baseUrl, query, imageWidth)
        } catch (e: Exception) {
            CrashReporter.logException(e)
            return emptyList()
        }

        val pages = result.query?.pages?.values
            ?.sortedBy { it.index }
            ?: return emptyList()

        return pages.mapNotNull { page ->
            val url = page.fullurl.ifBlank { page.canonicalurl }
            if (url.isBlank()) return@mapNotNull null
            Wikipedia(
                label = page.title,
                id = page.pageid,
                text = page.extract,
                imageUrl = page.thumbnail?.source,
                sourceUrl = url,
                wikipediaUrl = baseUrl,
                sourceName = context.getString(R.string.wikipedia_source),
            )
        }
    }

}