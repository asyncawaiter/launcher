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
) {
    val isCompleted: Boolean get() = completedAt != null
    val isArchived: Boolean get() = archivedAt != null
    val hasActiveTrigger: Boolean get() = !isCompleted && !isArchived && dueAt != null && alertTier != JotAlertTier.Passive
}

@Serializable
private data class JotBoardSnapshot(
    val version: Int = 1,
    val tasks: List<JotTask> = emptyList(),
)

object JotBoardRepository {
    private const val TAG = "JotBoardRepository"
    private const val FILE_NAME = "jot_board.json"
    private const val MAX_COMPLETED_HISTORY = 30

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
        val clean = text.trim()
        val effectiveTier = if (dueAt == null) JotAlertTier.Passive else alertTier
        val task = JotTask(
            text = clean,
            bucket = bucket,
            pinned = pinned,
            dueAt = dueAt,
            alertTier = effectiveTier,
            sourceCity = if (dueAt == null) null else sourceCity?.trim()?.takeIf { it.isNotEmpty() },
            sourceZoneId = if (dueAt == null) null else sourceZoneId?.trim()?.takeIf { it.isNotEmpty() },
        )
        mutate(context) { listOf(task) + it }
        JotAlarmScheduler.syncTaskAlarm(context, task)
        return task
    }

    fun updateTask(context: Context, updated: JotTask) {
        val normalized = if (updated.dueAt == null) {
            updated.copy(
                alertTier = JotAlertTier.Passive,
                sourceCity = null,
                sourceZoneId = null,
            )
        } else {
            updated
        }
        mutate(context, touching = normalized.id) { current ->
            current.map { if (it.id == normalized.id) normalized else it }
        }
        JotAlarmScheduler.syncTaskAlarm(context, normalized)
    }

    fun toggleComplete(context: Context, taskId: String): JotTask? {
        var result: JotTask? = null
        mutate(context, touching = taskId) { current ->
            val now = System.currentTimeMillis()
            current.map { task ->
                if (task.id == taskId) {
                    val toggled = if (task.isCompleted) {
                        task.copy(completedAt = null)
                    } else {
                        task.copy(completedAt = now)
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
        }
        return result
    }

    fun markCompleted(context: Context, taskId: String): JotTask? {
        var result: JotTask? = null
        mutate(context) { current ->
            val now = System.currentTimeMillis()
            current.map { task ->
                if (task.id == taskId && !task.isCompleted) {
                    task.copy(completedAt = now).also { result = it }
                } else {
                    task
                }
            }
        }
        JotAlarmScheduler.cancelTaskAlarm(context, taskId)
        JotAlarmScheduler.dismissNotification(context, taskId)
        return result
    }

    fun togglePin(context: Context, taskId: String) {
        mutate(context, touching = taskId) { current ->
            current.map { if (it.id == taskId) it.copy(pinned = !it.pinned) else it }
        }
    }

    fun setBucket(context: Context, taskId: String, bucket: JotBucket) {
        var updatedTask: JotTask? = null
        mutate(context) { current ->
            current.map { task ->
                if (task.id == taskId) {
                    val nextDue = if (bucket == JotBucket.Morning && task.dueAt == null) {
                        JotTimeParser.nextMorningMillis()
                    } else {
                        task.dueAt
                    }
                    task.copy(bucket = bucket, dueAt = nextDue).also { updatedTask = it }
                } else {
                    task
                }
            }
        }
        updatedTask?.let { JotAlarmScheduler.syncTaskAlarm(context, it) }
    }

    fun snoozeTask(
        context: Context,
        taskId: String,
        delayMinutes: Int? = null,
        targetTimeMillis: Long? = null,
        promoteToAlarm: Boolean = false,
    ): JotTask? {
        val nextTrigger = targetTimeMillis
            ?: (System.currentTimeMillis() + (delayMinutes ?: 10) * 60_000L)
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
                    ).also { updatedTask = it }
                } else {
                    task
                }
            }
        }
        JotAlarmScheduler.dismissNotification(context, taskId)
        updatedTask?.let { JotAlarmScheduler.syncTaskAlarm(context, it) }
        return updatedTask
    }

    fun deleteTask(context: Context, taskId: String): JotTask? {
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
                )
            ),
        )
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
        )
        mutate(context) { current ->
            if (current.any { it.id == restored.id }) current else listOf(restored) + current
        }
        JotAlarmScheduler.syncTaskAlarm(context, restored)
        return restored
    }

    fun deleteArchivedTask(context: Context, taskId: String): JotTask? {
        return JotArchive.take(context, taskId)
    }

    fun restoreArchivedTask(context: Context, task: JotTask) {
        JotArchive.add(context, listOf(task))
    }

    fun restoreTask(context: Context, task: JotTask) {
        JotArchive.take(context, task.id)
        val clean = task.copy(archivedAt = null)
        mutate(context) { current ->
            if (current.any { it.id == clean.id }) current else listOf(clean) + current
        }
        JotAlarmScheduler.syncTaskAlarm(context, clean)
    }

    /** Empties the board's Done list. The jots move to [JotArchive], where Search still finds them. */
    fun clearCompleted(context: Context) {
        mutate(context) { current ->
            JotArchive.add(context, current.filter { it.isCompleted })
            current.filter { !it.isCompleted }
        }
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

    private fun storageFile(context: Context): File =
        File(context.applicationContext.filesDir, FILE_NAME)

    private fun isStorageAvailable(context: Context): Boolean = try {
        context.applicationContext.getSystemService<UserManager>()?.isUserUnlocked != false
    } catch (_: RuntimeException) {
        false
    }
}
