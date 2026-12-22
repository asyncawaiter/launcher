package de.mm20.launcher2.ui.launcher.jot

import android.content.Context
import android.os.UserManager
import android.util.Log
import androidx.core.content.getSystemService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

@Serializable
enum class JotBucket {
    Now,
    Today,
    Morning,
}

@Serializable
enum class JotAlertTier {
    Passive,
    Nudge,
    Alarm,
}

@Serializable
data class JotTask(
    val id: String = UUID.randomUUID().toString(),
    val text: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val bucket: JotBucket = JotBucket.Now,
    val pinned: Boolean = false,
    val dueAt: Long? = null,
    val alertTier: JotAlertTier = JotAlertTier.Passive,
    val completedAt: Long? = null,
    val snoozeCount: Int = 0,
    val sourceCity: String? = null,
    val sourceZoneId: String? = null,
    val archivedAt: Long? = null,
    val updatedAt: Long = createdAt,
    val deletedAt: Long? = null,
) {
    val isCompleted: Boolean get() = completedAt != null
    val isArchived: Boolean get() = archivedAt != null
    val isDeleted: Boolean get() = deletedAt != null
    val hasActiveTrigger: Boolean get() = !isCompleted && !isArchived && !isDeleted && dueAt != null && alertTier != JotAlertTier.Passive
}

@Serializable
private data class JotBoardSnapshot(
    val version: Int = 1,
    val tasks: List<JotTask> = emptyList(),
)

@Serializable
private data class JotTombstoneSnapshot(
    val version: Int = 1,
    val tombstones: Map<String, Long> = emptyMap(),
)

object JotBoardRepository {
    private const val TAG = "JotBoardRepository"
    private const val FILE_NAME = "jot_board.json"
    private const val TOMBSTONE_FILE_NAME = "jot_sync_tombstones.json"
    private const val MAX_COMPLETED_HISTORY = 30
    private const val TOMBSTONE_RETENTION_MS = 90L * 24L * 3600_000L

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    private val lock = Any()
    @Volatile
    private var loaded = false

    private val _tasks = MutableStateFlow<List<JotTask>>(emptyList())
    val tasks: StateFlow<List<JotTask>> = _tasks.asStateFlow()

    private var tombstones: MutableMap<String, Long> = LinkedHashMap()

    fun ensureLoaded(context: Context) {
        JotArchive.ensureLoaded(context)
        if (loaded) return
        synchronized(lock) {
            if (loaded) return
            // Before the first unlock the file is out of reach. Reading it as "no jots" would let
            // the next save replace it, so wait for a later call instead.
            if (!isStorageAvailable(context)) return
            val file = storageFile(context)
            val parsed = if (file.exists()) {
                try {
                    json.decodeFromString<JotBoardSnapshot>(file.readText()).tasks
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to read jot_board.json, backing up corrupt file", e)
                    runCatching {
                        val backup = File(
                            context.applicationContext.filesDir,
                            "$FILE_NAME.corrupt-${System.currentTimeMillis()}"
                        )
                        file.copyTo(backup, overwrite = true)
                    }
                    emptyList()
                }
            } else {
                emptyList()
            }
            val tombFile = tombstoneFile(context)
            val parsedTombs = if (tombFile.exists()) {
                runCatching {
                    json.decodeFromString<JotTombstoneSnapshot>(tombFile.readText()).tombstones
                }.getOrDefault(emptyMap())
            } else {
                emptyMap()
            }
            tombstones = LinkedHashMap(parsedTombs)
            _tasks.value = parsed
            loaded = true
        }
    }

    fun getTask(context: Context, taskId: String): JotTask? {
        ensureLoaded(context)
        return _tasks.value.firstOrNull { it.id == taskId }
    }

    fun addTask(
        context: Context,
        text: String,
        bucket: JotBucket = JotBucket.Now,
        pinned: Boolean = false,
        dueAt: Long? = null,
        alertTier: JotAlertTier = JotAlertTier.Passive,
        sourceCity: String? = null,
        sourceZoneId: String? = null,
    ): JotTask {
        val now = System.currentTimeMillis()
        val clean = text.trim()
        val effectiveTier = if (dueAt == null) JotAlertTier.Passive else alertTier
        val task = JotTask(
            text = clean,
            createdAt = now,
            updatedAt = now,
            bucket = bucket,
            pinned = pinned,
            dueAt = dueAt,
            alertTier = effectiveTier,
            sourceCity = if (dueAt == null) null else sourceCity?.trim()?.takeIf { it.isNotEmpty() },
            sourceZoneId = if (dueAt == null) null else sourceZoneId?.trim()?.takeIf { it.isNotEmpty() },
        )
        mutate(context) { listOf(task) + it }
        JotAlarmScheduler.syncTaskAlarm(context, task)
        JotSyncEngine.notifyLocalMutation(context)
        return task
    }

    fun updateTask(context: Context, updated: JotTask) {
        val now = System.currentTimeMillis()
        val normalized = (if (updated.dueAt == null) {
            updated.copy(
                alertTier = JotAlertTier.Passive,
                sourceCity = null,
                sourceZoneId = null,
            )
        } else {
            updated
        }).copy(updatedAt = maxOf(now, updated.updatedAt + 1L), deletedAt = null)
        mutate(context, touching = normalized.id) { current ->
            current.map { if (it.id == normalized.id) normalized else it }
        }
        JotAlarmScheduler.syncTaskAlarm(context, normalized)
        JotSyncEngine.notifyLocalMutation(context)
    }

    fun toggleComplete(context: Context, taskId: String): JotTask? {
        var result: JotTask? = null
        mutate(context, touching = taskId) { current ->
            val now = System.currentTimeMillis()
            current.map { task ->
                if (task.id == taskId) {
                    val toggled = if (task.isCompleted) {
                        task.copy(completedAt = null, updatedAt = maxOf(now, task.updatedAt + 1L))
                    } else {
                        task.copy(completedAt = now, updatedAt = maxOf(now, task.updatedAt + 1L))
                    }
                    result = toggled
                    toggled
                } else {
                    task
                }
            }
        }
        result?.let {
            JotAlarmScheduler.dismissNotification(context, it.id)
            JotAlarmScheduler.syncTaskAlarm(context, it)
            JotSyncEngine.notifyLocalMutation(context)
        }
        return result
    }

    fun markCompleted(context: Context, taskId: String): JotTask? {
        var result: JotTask? = null
        mutate(context) { current ->
            val now = System.currentTimeMillis()
            current.map { task ->
                if (task.id == taskId && !task.isCompleted) {
                    task.copy(completedAt = now, updatedAt = maxOf(now, task.updatedAt + 1L)).also { result = it }
                } else {
                    task
                }
            }
        }
        JotAlarmScheduler.cancelTaskAlarm(context, taskId)
        JotAlarmScheduler.dismissNotification(context, taskId)
        if (result != null) JotSyncEngine.notifyLocalMutation(context)
        return result
    }

    fun togglePin(context: Context, taskId: String) {
        val now = System.currentTimeMillis()
        mutate(context, touching = taskId) { current ->
            current.map {
                if (it.id == taskId) {
                    it.copy(pinned = !it.pinned, updatedAt = maxOf(now, it.updatedAt + 1L))
                } else {
                    it
                }
            }
        }
        JotSyncEngine.notifyLocalMutation(context)
    }

    fun setBucket(context: Context, taskId: String, bucket: JotBucket) {
        val now = System.currentTimeMillis()
        var updatedTask: JotTask? = null
        mutate(context) { current ->
            current.map { task ->
                if (task.id == taskId) {
                    val nextDue = if (bucket == JotBucket.Morning && task.dueAt == null) {
                        JotTimeParser.nextMorningMillis()
                    } else {
                        task.dueAt
                    }
                    task.copy(
                        bucket = bucket,
                        dueAt = nextDue,
                        updatedAt = maxOf(now, task.updatedAt + 1L),
                    ).also { updatedTask = it }
                } else {
                    task
                }
            }
        }
        updatedTask?.let {
            JotAlarmScheduler.syncTaskAlarm(context, it)
            JotSyncEngine.notifyLocalMutation(context)
        }
    }

    fun snoozeTask(
        context: Context,
        taskId: String,
        delayMinutes: Int? = null,
        targetTimeMillis: Long? = null,
        promoteToAlarm: Boolean = false,
    ): JotTask? {
        val now = System.currentTimeMillis()
        val nextTrigger = targetTimeMillis
            ?: (now + (delayMinutes ?: 10) * 60_000L)
        var updatedTask: JotTask? = null
        mutate(context, touching = taskId) { current ->
            current.map { task ->
                if (task.id == taskId) {
                    val tier = when {
                        promoteToAlarm -> JotAlertTier.Alarm
                        task.alertTier == JotAlertTier.Passive -> JotAlertTier.Nudge
                        else -> task.alertTier
                    }
                    task.copy(
                        completedAt = null,
                        dueAt = nextTrigger,
                        alertTier = tier,
                        snoozeCount = task.snoozeCount + 1,
                        updatedAt = maxOf(now, task.updatedAt + 1L),
                    ).also { updatedTask = it }
                } else {
                    task
                }
            }
        }
        JotAlarmScheduler.dismissNotification(context, taskId)
        updatedTask?.let {
            JotAlarmScheduler.syncTaskAlarm(context, it)
            JotSyncEngine.notifyLocalMutation(context)
        }
        return updatedTask
    }

    fun deleteTask(context: Context, taskId: String): JotTask? {
        val now = System.currentTimeMillis()
        var removed: JotTask? = null
        mutate(context, touching = taskId) { current ->
            current.filter { task ->
                if (task.id == taskId) {
                    removed = task
                    false
                } else {
                    true
                }
            }
        }
        if (removed != null) {
            recordTombstone(context, taskId, now)
            JotSyncEngine.notifyLocalMutation(context)
        }
        JotAlarmScheduler.cancelTaskAlarm(context, taskId)
        JotAlarmScheduler.dismissNotification(context, taskId)
        return removed
    }

    /**
     * Moves a jot off the home screen into [JotArchive], keeping it restorable later without
     * firing alarms while parked. Returns the original task for Undo.
     */
    fun archiveTask(context: Context, taskId: String): JotTask? {
        var removed: JotTask? = null
        val now = System.currentTimeMillis()
        mutate(context) { current ->
            current.filter { task ->
                if (task.id == taskId) {
                    removed = task
                    false
                } else {
                    true
                }
            }
        }
        val archived = removed ?: return null
        JotAlarmScheduler.cancelTaskAlarm(context, taskId)
        JotAlarmScheduler.dismissNotification(context, taskId)
        JotArchive.add(
            context,
            listOf(
                archived.copy(
                    pinned = false,
                    archivedAt = now,
                    updatedAt = maxOf(now, archived.updatedAt + 1L),
                )
            ),
        )
        JotSyncEngine.notifyLocalMutation(context)
        return archived
    }

    /**
     * Moves an archived or previously completed jot from [JotArchive] back onto the home screen.
     * Expired due times are cleared so restored jots do not immediately fire stale alarms.
     */
    fun unarchiveTask(context: Context, taskId: String): JotTask? {
        val archived = JotArchive.take(context, taskId) ?: return null
        val now = System.currentTimeMillis()
        val dueIsFuture = archived.dueAt != null && archived.dueAt > now
        val restored = archived.copy(
            archivedAt = null,
            completedAt = null,
            dueAt = if (dueIsFuture) archived.dueAt else null,
            alertTier = if (dueIsFuture) archived.alertTier else JotAlertTier.Passive,
            sourceCity = if (dueIsFuture) archived.sourceCity else null,
            sourceZoneId = if (dueIsFuture) archived.sourceZoneId else null,
            updatedAt = maxOf(now, archived.updatedAt + 1L),
            deletedAt = null,
        )
        mutate(context) { current ->
            if (current.any { it.id == restored.id }) current else listOf(restored) + current
        }
        JotAlarmScheduler.syncTaskAlarm(context, restored)
        JotSyncEngine.notifyLocalMutation(context)
        return restored
    }

    fun deleteArchivedTask(context: Context, taskId: String): JotTask? {
        val removed = JotArchive.take(context, taskId)
        if (removed != null) {
            recordTombstone(context, taskId, System.currentTimeMillis())
            JotSyncEngine.notifyLocalMutation(context)
        }
        return removed
    }

    fun restoreArchivedTask(context: Context, task: JotTask) {
        val now = System.currentTimeMillis()
        clearTombstone(context, task.id)
        JotArchive.add(context, listOf(task.copy(updatedAt = maxOf(now, task.updatedAt + 1L), deletedAt = null)))
        JotSyncEngine.notifyLocalMutation(context)
    }

    fun restoreTask(context: Context, task: JotTask) {
        val now = System.currentTimeMillis()
        clearTombstone(context, task.id)
        JotArchive.take(context, task.id)
        val clean = task.copy(
            archivedAt = null,
            deletedAt = null,
            updatedAt = maxOf(now, task.updatedAt + 1L),
        )
        mutate(context) { current ->
            if (current.any { it.id == clean.id }) current else listOf(clean) + current
        }
        JotAlarmScheduler.syncTaskAlarm(context, clean)
        JotSyncEngine.notifyLocalMutation(context)
    }

    /** Empties the board's Done list. The jots move to [JotArchive], where Search still finds them. */
    fun clearCompleted(context: Context) {
        val now = System.currentTimeMillis()
        var moved = false
        mutate(context) { current ->
            val finished = current.filter { it.isCompleted }.map {
                it.copy(archivedAt = it.archivedAt ?: now, updatedAt = maxOf(now, it.updatedAt + 1L))
            }
            if (finished.isNotEmpty()) {
                moved = true
                JotArchive.add(context, finished)
            }
            current.filter { !it.isCompleted }
        }
        if (moved) JotSyncEngine.notifyLocalMutation(context)
    }

    fun rescheduleAllActiveAlarms(context: Context) {
        ensureLoaded(context)
        val now = System.currentTimeMillis()
        _tasks.value.forEach { task ->
            val due = task.dueAt ?: return@forEach
            if (!task.hasActiveTrigger) return@forEach
            if (due > now - 60_000L) {
                JotAlarmScheduler.syncTaskAlarm(context, task)
            } else {
                // Missed while powered off or rebooting: surface immediately so it isn't silently lost.
                JotAlarmScheduler.postMissedAlarmNotification(context, task)
            }
        }
    }

    /**
     * Collects all local board tasks, archived tasks, and delete tombstones modified after
     * [sinceMillis] (or everything when [sinceMillis] <= 0) for upload in `/v1/sync`.
     */
    internal fun exportForSync(context: Context, sinceMillis: Long): List<JotTask>? {
        ensureLoaded(context)
        if (!loaded || !JotArchive.ensureLoadedBlocking(context)) return null
        val archived = JotArchive.snapshotBlocking(context)
        val (board, tombs) = synchronized(lock) {
            _tasks.value to HashMap(tombstones)
        }
        val byId = LinkedHashMap<String, JotTask>()
        archived.forEach { task ->
            val withArchive = if (task.archivedAt == null && !task.isCompleted) {
                task.copy(archivedAt = task.createdAt)
            } else {
                task
            }
            byId[withArchive.id] = withArchive
        }
        board.forEach { task -> byId[task.id] = task }
        tombs.forEach { (id, deletedAt) ->
            val existing = byId[id]
            if (existing == null || deletedAt >= existing.updatedAt) {
                byId[id] = JotTask(
                    id = id,
                    text = existing?.text.orEmpty(),
                    createdAt = existing?.createdAt ?: deletedAt,
                    updatedAt = deletedAt,
                    deletedAt = deletedAt,
                )
            }
        }
        return if (sinceMillis <= 0L) {
            byId.values.toList()
        } else {
            byId.values.filter { it.updatedAt > sinceMillis }
        }
    }

    /**
     * Merges remote sync deltas into local board + archive + tombstones using LWW (`updatedAt`),
     * and reconciles exact AlarmManager triggers for every changed task without echoing back.
     */
    internal fun applyRemoteSync(context: Context, remoteRecords: List<JotTask>): Boolean {
        if (remoteRecords.isEmpty()) return true
        ensureLoaded(context)
        if (!loaded || !JotArchive.ensureLoadedBlocking(context)) return false
        val currentArchive = JotArchive.snapshotBlocking(context)
        val outcome = synchronized(lock) {
            val merged = mergeJotSyncState(
                localBoard = _tasks.value,
                localArchive = currentArchive,
                localTombstones = tombstones,
                remote = remoteRecords,
                nowMillis = System.currentTimeMillis(),
                tombstoneRetentionMs = TOMBSTONE_RETENTION_MS,
            )
            if (merged.boardChanged) {
                _tasks.value = merged.board
                persistLocked(context, merged.board)
            }
            if (merged.tombstonesChanged) {
                tombstones = LinkedHashMap(merged.tombstones)
                persistTombstonesLocked(context, tombstones)
            }
            merged
        }
        if (outcome.archiveChanged) {
            JotArchive.replaceFromSync(context, outcome.archive)
        }
        outcome.alarmsToSync.forEach { task ->
            JotAlarmScheduler.syncTaskAlarm(context, task)
        }
        outcome.alarmsToCancel.forEach { taskId ->
            JotAlarmScheduler.cancelTaskAlarm(context, taskId)
            JotAlarmScheduler.dismissNotification(context, taskId)
        }
        return true
    }

    /** Keeps the newest [MAX_COMPLETED_HISTORY] finished jots on the board and archives the rest. */
    private fun trimCompleted(context: Context, tasks: List<JotTask>): List<JotTask> {
        val completed = tasks.filter { it.isCompleted }
        if (completed.size <= MAX_COMPLETED_HISTORY) return tasks
        val overflow = completed
            .sortedByDescending { it.completedAt ?: 0L }
            .drop(MAX_COMPLETED_HISTORY)
        JotArchive.add(context, overflow)
        val archived = overflow.mapTo(HashSet()) { it.id }
        return tasks.filterNot { it.id in archived }
    }

    /**
     * @param touching the jot the change is about. If it has left the board for the archive it is
     * brought back first, so an old finished jot can be reopened, edited or deleted like any other.
     */
    private fun mutate(
        context: Context,
        touching: String? = null,
        transform: (List<JotTask>) -> List<JotTask>,
    ) {
        ensureLoaded(context)
        synchronized(lock) {
            // Storage is out of reach: changing what is in memory now would be lost, or worse, saved
            // over the real file later.
            if (!loaded) return
            var current = _tasks.value
            if (touching != null && current.none { it.id == touching }) {
                JotArchive.take(context, touching)?.let { current = current + it }
            }
            val next = trimCompleted(context, transform(current))
            _tasks.value = next
            persistLocked(context, next)
        }
    }

    private fun recordTombstone(context: Context, taskId: String, deletedAt: Long) {
        ensureLoaded(context)
        synchronized(lock) {
            if (!loaded) return
            tombstones[taskId] = maxOf(deletedAt, tombstones[taskId] ?: 0L)
            persistTombstonesLocked(context, tombstones)
        }
    }

    private fun clearTombstone(context: Context, taskId: String) {
        ensureLoaded(context)
        synchronized(lock) {
            if (!loaded) return
            if (tombstones.remove(taskId) != null) {
                persistTombstonesLocked(context, tombstones)
            }
        }
    }

    private fun persistLocked(context: Context, tasks: List<JotTask>) {
        try {
            val appCtx = context.applicationContext
            val target = storageFile(appCtx)
            val tmp = File(appCtx.filesDir, "$FILE_NAME.tmp")
            tmp.writeText(json.encodeToString(JotBoardSnapshot(version = 1, tasks = tasks)))
            if (!tmp.renameTo(target)) {
                target.writeText(tmp.readText())
                tmp.delete()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to persist jot_board.json", e)
        }
    }

    private fun persistTombstonesLocked(context: Context, map: Map<String, Long>) {
        try {
            val appCtx = context.applicationContext
            val target = tombstoneFile(appCtx)
            val tmp = File(appCtx.filesDir, "$TOMBSTONE_FILE_NAME.tmp")
            tmp.writeText(json.encodeToString(JotTombstoneSnapshot(version = 1, tombstones = map)))
            if (!tmp.renameTo(target)) {
                target.writeText(tmp.readText())
                tmp.delete()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to persist jot_sync_tombstones.json", e)
        }
    }

    private fun storageFile(context: Context): File =
        File(context.applicationContext.filesDir, FILE_NAME)

    private fun tombstoneFile(context: Context): File =
        File(context.applicationContext.filesDir, TOMBSTONE_FILE_NAME)

    private fun isStorageAvailable(context: Context): Boolean = try {
        context.applicationContext.getSystemService<UserManager>()?.isUserUnlocked != false
    } catch (_: RuntimeException) {
        false
    }
}
