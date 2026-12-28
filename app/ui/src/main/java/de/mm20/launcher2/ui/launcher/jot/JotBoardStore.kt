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
    val note: String? = null,
    val checklist: List<JotChecklistItem> = emptyList(),
    /** See [JotSchedule] for these four. */
    val endAt: Long? = null,
    val allDay: Boolean = false,
    val remindBeforeMinutes: Int = 0,
    val repeat: JotRepeat? = null,
    /** Rings next at this time instead. Set where moving [dueAt] would lose the real due time. */
    val snoozedUntil: Long? = null,
    /** Where a jot was dragged to, on the scale of [createdAt]. Kept on this device, never synced. */
    val sortAt: Long? = null,
) {
    val sortKey: Long get() = sortAt ?: createdAt

    val isCompleted: Boolean get() = completedAt != null

    /** Holds something that a client or server from before these fields does not know about. */
    val hasDetails: Boolean
        get() = note != null || checklist.isNotEmpty() || endAt != null || allDay ||
            remindBeforeMinutes > 0 || repeat != null || snoozedUntil != null
    val isArchived: Boolean get() = archivedAt != null
    val isDeleted: Boolean get() = deletedAt != null
    val hasActiveTrigger: Boolean get() = !isCompleted && !isArchived && !isDeleted && dueAt != null && alertTier != JotAlertTier.Passive
}

/** Fields added later all have defaults, so files from every earlier version load as they are. */
@Serializable
internal data class JotBoardSnapshot(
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

    internal val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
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
        schedule: JotSchedule? = dueAt?.let {
            JotSchedule(
                dueAt = it,
                sourceCity = sourceCity?.trim()?.takeIf { city -> city.isNotEmpty() },
                sourceZoneId = sourceZoneId?.trim()?.takeIf { zone -> zone.isNotEmpty() },
            )
        },
    ): JotTask {
        val now = System.currentTimeMillis()
        val clean = text.trim()
        val task = JotTask(
            text = clean,
            createdAt = now,
            updatedAt = now,
            bucket = bucket,
            pinned = pinned,
            alertTier = alertTier,
        ).withSchedule(schedule).normalizedSchedule()
        mutate(context) { listOf(task) + it }
        JotAlarmScheduler.syncTaskAlarm(context, task)
        JotSyncEngine.notifyLocalMutation(context)
        return task
    }

    fun updateTask(context: Context, updated: JotTask) {
        val now = System.currentTimeMillis()
        val normalized = updated.normalizedSchedule()
            .copy(updatedAt = maxOf(now, updated.updatedAt + 1L), deletedAt = null)
        mutate(context, touching = normalized.id) { current ->
            current.map { if (it.id == normalized.id) normalized else it }
        }
        JotAlarmScheduler.syncTaskAlarm(context, normalized)
        JotSyncEngine.notifyLocalMutation(context)
    }

    /**
     * Saves what an editor changed on top of the jot as it is now, wherever it is now.
     * Returns null when it has been deleted in the meantime.
     */
    fun saveEdit(context: Context, base: JotTask, edited: JotTask): JotTask? {
        getTask(context, base.id)?.let { current ->
            updateTask(context, mergeJotEdit(base, edited, current))
            return getTask(context, base.id)
        }
        val parked = JotArchive.tasks.value.firstOrNull { it.id == base.id } ?: return null
        val updated = mergeJotEdit(base, edited, parked).normalizedSchedule()
            .copy(updatedAt = maxOf(System.currentTimeMillis(), parked.updatedAt + 1L))
        JotArchive.add(context, listOf(updated))
        JotSyncEngine.notifyLocalMutation(context)
        return updated
    }

    /**
     * Ticks [task] off within [tasks]. The one place this happens, so that a repeating jot moves on
     * however it was finished. Call from inside [mutate].
     */
    private fun finish(context: Context, tasks: List<JotTask>, task: JotTask, now: Long): Pair<List<JotTask>, JotTask> {
        val (next, done) = JotScheduleMath.complete(task, now)
        if (done != null) clearTombstone(context, done.id)
        val others = tasks.filterNot { it.id == done?.id }.map { if (it.id == task.id) next else it }
        return (listOfNotNull(done) + others) to next
    }

    /** Takes back finishing the repeating jot [before], along with the finished copy it left. */
    fun undoOccurrence(context: Context, before: JotTask) {
        val now = System.currentTimeMillis()
        val copyId = JotScheduleMath.doneCopyId(before)
        var restored: JotTask? = null
        mutate(context, touching = before.id) { current ->
            current.filterNot { it.id == copyId }.map {
                if (it.id != before.id) return@map it
                before.copy(updatedAt = maxOf(now, it.updatedAt + 1L)).also { task -> restored = task }
            }
        }
        JotArchive.take(context, copyId)
        recordTombstone(context, copyId, now)
        restored?.let { JotAlarmScheduler.syncTaskAlarm(context, it) }
        JotSyncEngine.notifyLocalMutation(context)
    }

    fun toggleComplete(context: Context, taskId: String): JotTask? {
        var result: JotTask? = null
        mutate(context, touching = taskId) { current ->
            val now = System.currentTimeMillis()
            val task = current.firstOrNull { it.id == taskId } ?: return@mutate current
            if (task.isCompleted) {
                val reopened = task.copy(completedAt = null, updatedAt = maxOf(now, task.updatedAt + 1L))
                result = reopened
                current.map { if (it.id == taskId) reopened else it }
            } else {
                val (tasks, finished) = finish(context, current, task, now)
                result = finished
                tasks
            }
        }
        result?.let {
            JotAlarmScheduler.dismissNotification(context, it.id)
            JotAlarmScheduler.syncTaskAlarm(context, it)
            JotSyncEngine.notifyLocalMutation(context)
        }
        return result
    }

    /** Returns the jot as it is afterwards: finished, or moved to its next occurrence. */
    fun markCompleted(context: Context, taskId: String): JotTask? {
        var result: JotTask? = null
        mutate(context) { current ->
            val task = current.firstOrNull { it.id == taskId && !it.isCompleted } ?: return@mutate current
            val (tasks, finished) = finish(context, current, task, System.currentTimeMillis())
            result = finished
            tasks
        }
        JotAlarmScheduler.cancelTaskAlarm(context, taskId)
        JotAlarmScheduler.dismissNotification(context, taskId)
        result?.let { JotAlarmScheduler.syncTaskAlarm(context, it) }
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

    /** @param ids the jots of one section, oldest place first. */
    fun reorder(context: Context, ids: List<String>) = mutate(context) { it.reordered(ids) }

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
                    val keepsDue = JotScheduleMath.snoozeKeepsDue(task)
                    task.copy(
                        completedAt = null,
                        dueAt = if (keepsDue) task.dueAt else nextTrigger,
                        snoozedUntil = if (keepsDue) nextTrigger else null,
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
     * Expired due times are cleared, or moved to the next occurrence for a repeating jot, so
     * restored jots do not immediately fire stale alarms.
     */
    fun unarchiveTask(context: Context, taskId: String): JotTask? {
        val archived = JotArchive.take(context, taskId) ?: return null
        val now = System.currentTimeMillis()
        val isAhead = JotScheduleMath.endsAt(archived)?.let { it > now } == true
        val scheduled = when {
            isAhead -> archived
            else -> JotScheduleMath.nextOccurrence(archived, now) ?: archived.withoutSchedule()
        }
        val restored = scheduled.copy(
            archivedAt = null,
            completedAt = null,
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
            if (!task.hasActiveTrigger) return@forEach
            if (JotScheduleMath.nextAlertAt(task, now) != null) {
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
    internal fun applyRemoteSync(
        context: Context,
        remoteRecords: List<JotTask>,
        legacyIds: Set<String> = emptySet(),
    ): Boolean {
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
                legacyIds = legacyIds,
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
        // Cancel first: a repeating jot finished elsewhere is in both lists.
        outcome.alarmsToCancel.forEach { taskId ->
            JotAlarmScheduler.cancelTaskAlarm(context, taskId)
            JotAlarmScheduler.dismissNotification(context, taskId)
        }
        outcome.alarmsToSync.forEach { task ->
            JotAlarmScheduler.syncTaskAlarm(context, task)
        }
        // Next occurrences were worked out here, so the other devices have yet to hear of them.
        if (outcome.advancedRepeats) JotSyncEngine.notifyLocalMutation(context)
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
