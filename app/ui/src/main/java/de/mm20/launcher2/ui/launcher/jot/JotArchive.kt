package de.mm20.launcher2.ui.launcher.jot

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
import kotlinx.serialization.Serializable

@Serializable
internal data class JotArchiveSnapshot(
    val version: Int = 1,
    val tasks: List<JotTask> = emptyList(),
)

/**
 * Finished jots that have left the board. The board keeps its Done list short; everything older
 * moves here, where Search can still find it. Kept in its own file so the board's file stays what
 * every earlier version wrote and can read.
 *
 * The file is read and written on one background thread, in order. What is in memory changes at
 * once, under a lock, so the board never waits on storage.
 */
object JotArchive {
    const val Capacity = 200

    private val file = PrivateJsonFile("jot_archive.json", JotArchiveSnapshot.serializer())

    @OptIn(ExperimentalCoroutinesApi::class)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    private val lock = Any()

    @Volatile
    private var loadStarted = false

    private val _tasks = MutableStateFlow<List<JotTask>>(emptyList())

    /** Newest completion first. */
    val tasks: StateFlow<List<JotTask>> = _tasks.asStateFlow()

    fun ensureLoaded(context: Context) {
        if (loadStarted) return
        val app = context.applicationContext
        synchronized(lock) {
            // Before the first unlock the file cannot be read. Try again on the next call.
            if (loadStarted || !file.isAvailable(app)) return
            loadStarted = true
        }
        scope.launch {
            val saved = file.read(app)?.tasks.orEmpty()
            if (saved.isEmpty()) return@launch
            val merged = synchronized(lock) {
                // Anything archived while the file was being read is newer than the file.
                settle(_tasks.value + saved).also { _tasks.value = it }
            }
            if (merged != saved) file.write(app, JotArchiveSnapshot(tasks = merged))
        }
    }

    internal fun ensureLoadedBlocking(context: Context): Boolean {
        val app = context.applicationContext
        if (!file.isAvailable(app)) return false
        synchronized(lock) {
            if (!loadStarted) {
                loadStarted = true
                val saved = file.read(app)?.tasks.orEmpty()
                if (saved.isNotEmpty()) {
                    _tasks.value = settle(_tasks.value + saved)
                }
            }
        }
        return true
    }

    internal fun snapshotBlocking(context: Context): List<JotTask> {
        ensureLoadedBlocking(context)
        return synchronized(lock) { _tasks.value }
    }

    internal fun replaceFromSync(context: Context, tasks: List<JotTask>) {
        val app = context.applicationContext
        if (!file.isAvailable(app)) return
        val settled = synchronized(lock) {
            loadStarted = true
            settle(tasks).also { _tasks.value = it }
        }
        file.write(app, JotArchiveSnapshot(tasks = settled))
    }

    internal fun add(context: Context, finished: List<JotTask>) {
        if (finished.isEmpty()) return
        change(context) { finished + it }
    }

    /** Removes the jot with [id] and returns it, so the board can take it back. */
    internal fun take(context: Context, id: String): JotTask? {
        var taken: JotTask? = null
        change(context) { current ->
            taken = current.firstOrNull { it.id == id }
            if (taken == null) current else current.filterNot { it.id == id }
        }
        return taken
    }

    private fun change(context: Context, transform: (List<JotTask>) -> List<JotTask>) {
        ensureLoaded(context)
        val app = context.applicationContext
        synchronized(lock) {
            val current = _tasks.value
            val changed = settle(transform(current))
            if (changed == current) return
            _tasks.value = changed
        }
        // Writes what is held when its turn comes, not what was held when it was asked for: a
        // write queued behind the first read must not put back a list from before that read.
        scope.launch { file.write(app, JotArchiveSnapshot(tasks = _tasks.value)) }
    }

    private fun settle(tasks: List<JotTask>): List<JotTask> = tasks
        .distinctBy { it.id }
        .sortedByDescending { maxOf(it.archivedAt ?: 0L, it.completedAt ?: 0L, it.createdAt) }
        .take(Capacity)
}
