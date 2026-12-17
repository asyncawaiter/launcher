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
 */
class SearchHistoryStore(private val capacity: Int = DefaultCapacity) {

    var entries: List<String> = emptyList()
        private set

    /** Returns true if [query] changed the history. */
    fun record(query: String): Boolean {
        val clean = query.trim().replace(whitespace, " ")
        if (clean.length < MinLength) return false
        val next = (listOf(clean) + entries.filterNot { it.equals(clean, ignoreCase = true) }).take(capacity)
        if (next == entries) return false
        entries = next
        return true
    }

    fun clear() {
        entries = emptyList()
    }

    /** Replaces the history with what was saved, cleaned up the way [record] would have. */
    fun restore(saved: List<String>) {
        entries = emptyList()
        saved.asReversed().forEach { record(it) }
    }

    companion object {
        const val DefaultCapacity = 12

        /** A single character is never worth offering again. */
        const val MinLength = 2

        private val whitespace = Regex("\\s+")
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
        store.restore(file.read(context).orEmpty())
        loaded = true
        _queries.value = store.entries
        return true
    }

    private fun save(context: Context) {
        _queries.value = store.entries
        file.write(context, store.entries)
    }
}
