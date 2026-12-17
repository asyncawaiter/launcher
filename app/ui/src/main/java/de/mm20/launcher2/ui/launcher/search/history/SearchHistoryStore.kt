package de.mm20.launcher2.ui.launcher.search.history

import android.content.Context
import de.mm20.launcher2.ui.utils.PrivateJsonFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer

/**
 * The queries that last led somewhere, most recent first. A query used again moves to the front
 * instead of appearing twice, whatever its capitalisation.
 *
 * Only a query of at least [MinLength] characters is kept. Anything shorter is a fragment of a
 * word, typed on the way to something else, and offering it again helps nobody.
 */
class SearchHistoryStore(private val capacity: Int = DefaultCapacity) {

    var entries: List<String> = emptyList()
        private set

    /** Returns true if [query] changed the history. */
    fun record(query: String): Boolean {
        val clean = clean(query)
        if (!isWorthKeeping(clean)) return false
        val next = (listOf(clean) + entries.filterNot { it.equals(clean, ignoreCase = true) }).take(capacity)
        if (next == entries) return false
        entries = next
        return true
    }

    fun clear() {
        entries = emptyList()
    }

    /**
     * Replaces the history with what was saved, cleaned up the way [record] would have: entries
     * that are too short to keep, such as ones saved before [MinLength] was what it is, are dropped.
     *
     * Returns true if that changed anything, which means the saved copy should be written again.
     */
    fun restore(saved: List<String>): Boolean {
        entries = emptyList()
        saved.asReversed().forEach { record(it) }
        return entries != saved
    }

    companion object {
        const val DefaultCapacity = 12

        /** One or two characters are the start of a word, never a search worth offering again. */
        const val MinLength = 3

        private val whitespace = Regex("\\s+")

        private fun clean(query: String): String = query.trim().replace(whitespace, " ")

        /** Whether [query] would be kept by [record]. */
        fun isWorthKeeping(query: String): Boolean = clean(query).length >= MinLength
    }
}

/** [SearchHistoryStore] kept in `search_history.json`. All file access happens off the main thread. */
@OptIn(ExperimentalCoroutinesApi::class)
object SearchHistoryRepository {

    private val file = PrivateJsonFile("search_history.json", ListSerializer(String.serializer()))
    private val store = SearchHistoryStore()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    private var loaded = false

    private val _queries = MutableStateFlow<List<String>>(emptyList())
    val queries: StateFlow<List<String>> = _queries.asStateFlow()

    /**
     * What is typed in Search at the moment. It is only a draft: it becomes history when
     * [commitDraft] says it led somewhere, and never just because the screen was left.
     */
    @Volatile
    var draft: String = ""

    /** Records [draft]. Called when a result was opened, by whatever opened it. */
    fun commitDraft(context: Context) {
        val query = draft
        if (SearchHistoryStore.isWorthKeeping(query)) record(context, query)
    }

    fun ensureLoaded(context: Context) {
        val appContext = context.applicationContext
        scope.launch { load(appContext) }
    }

    fun record(context: Context, query: String) {
        val appContext = context.applicationContext
        scope.launch {
            if (!load(appContext)) return@launch
            if (store.record(query)) save(appContext)
        }
    }

    fun clear(context: Context) {
        val appContext = context.applicationContext
        scope.launch {
            if (!load(appContext)) return@launch
            store.clear()
            save(appContext)
        }
    }

    /** Only ever runs on the single-threaded [scope]. False while storage is still locked. */
    private fun load(context: Context): Boolean {
        if (loaded) return true
        if (!file.isAvailable(context)) return false
        val pruned = store.restore(file.read(context).orEmpty())
        loaded = true
        _queries.value = store.entries
        // What was dropped on the way in is dropped from the file too.
        if (pruned) file.write(context, store.entries)
        return true
    }

    private fun save(context: Context) {
        _queries.value = store.entries
        file.write(context, store.entries)
    }
}
