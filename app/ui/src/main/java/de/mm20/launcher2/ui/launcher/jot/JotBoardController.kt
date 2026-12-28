package de.mm20.launcher2.ui.launcher.jot

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.ZoneId

internal enum class JotVaultTab { Upcoming, Archived, Done }

/** The board's tasks, split into the sections it renders. Built once per change of the store. */
@Immutable
internal data class JotBoardModel(
    /** Pinned jots. Untimed ones sit at the top; timed ones keep their place on the timeline, however far off. */
    val pinned: List<JotTask>,
    /** Unpinned armed nudges and alarms within the 1-week rolling window, soonest first. */
    val scheduled: List<JotTask>,
    /** Unpinned morning jots without an armed reminder. */
    val morning: List<JotTask>,
    /** Everything else that is still open; newest last, so it lands next to the capture bar. */
    val today: List<JotTask>,
    /** Unpinned armed reminders beyond the 1-week rolling window, soonest first. */
    val upcoming: List<JotTask>,
    val completed: List<JotTask>,
) {
    val timed: List<JotTask> = (pinned + scheduled)
        .filter { it.hasActiveTrigger }
        .sortedWith(
            compareBy<JotTask> { it.dueAt ?: Long.MAX_VALUE }
                .thenByDescending { it.alertTier == JotAlertTier.Alarm }
                .thenBy { it.createdAt }
        )

    /** The collapsed Cover timeline: the next three, plus every pinned jot wherever it falls. */
    val coverTimed: List<JotTask> =
        if (timed.size < 5) timed else timed.filterIndexed { index, task -> index < 3 || task.pinned }

    /** Pinned jots without an active scheduled reminder; rendered at the top of the untimed list. */
    val untimedPinned: List<JotTask> = pinned.filter { !it.hasActiveTrigger }.sortedByDescending { it.sortKey }

    private val allArmed: List<JotTask> = (timed + upcoming)
        .filter { it.hasActiveTrigger }

    val nextAlert: JotTask? get() = timed.firstOrNull()
    val hasArmedAlarm: Boolean = allArmed.any { it.alertTier == JotAlertTier.Alarm }
    val hasArmedNudge: Boolean = allArmed.any { it.alertTier == JotAlertTier.Nudge }

    companion object {
        fun from(
            tasks: List<JotTask>,
            nowMillis: Long = System.currentTimeMillis(),
            zone: ZoneId = ZoneId.systemDefault(),
        ): JotBoardModel {
            val active = tasks.filter { !it.isCompleted && !it.isArchived }
            val (beyondWindow, homeActive) = active.partition { it.waitsInUpcoming(nowMillis, zone) }
            val upcoming = beyondWindow.sortedWith(
                compareBy<JotTask> { it.dueAt ?: Long.MAX_VALUE }
                    .thenByDescending { it.alertTier == JotAlertTier.Alarm }
            )
            val pinned = homeActive
                .filter { it.pinned }
                .sortedWith(
                    compareBy<JotTask> { it.dueAt ?: Long.MAX_VALUE }
                        .thenByDescending { it.alertTier == JotAlertTier.Alarm }
                        .thenByDescending { it.createdAt }
                )
            val unpinned = homeActive.filter { !it.pinned }
            val scheduled = unpinned
                .filter { it.hasActiveTrigger }
                .sortedWith(
                    compareBy<JotTask> { it.dueAt ?: Long.MAX_VALUE }
                        .thenByDescending { it.alertTier == JotAlertTier.Alarm }
                )
            val unscheduled = unpinned.filter { !it.hasActiveTrigger }
            return JotBoardModel(
                pinned = pinned,
                scheduled = scheduled,
                morning = unscheduled
                    .filter { it.bucket == JotBucket.Morning }
                    .sortedBy { it.sortKey },
                today = unscheduled
                    .filter { it.bucket != JotBucket.Morning }
                    .sortedWith(
                        compareBy<JotTask> { if (it.sortAt != null || it.bucket == JotBucket.Now) 0 else 1 }
                            .thenBy { it.sortKey }
                    ),
                upcoming = upcoming,
                completed = tasks
                    .filter { it.isCompleted }
                    .sortedByDescending { it.completedAt ?: 0L },
            )
        }
    }
}

/** Too far off for the home screen, unless a pin keeps it there. */
internal fun JotTask.waitsInUpcoming(
    nowMillis: Long = System.currentTimeMillis(),
    zone: ZoneId = ZoneId.systemDefault(),
): Boolean = !pinned && hasActiveTrigger && JotTimeParser.isBeyondHomeRollingWindow(dueAt, nowMillis, zone)

/** One lazy list item. */
@Immutable
internal sealed interface JotRow {
    val key: String

    data class Section(override val key: String, val title: String) : JotRow

    data class Active(val task: JotTask, val first: Boolean, val last: Boolean) : JotRow {
        override val key: String get() = task.id
    }

    data class DoneHeader(val count: Int, val expanded: Boolean) : JotRow {
        override val key: String get() = "done_header"
    }

    data class Completed(val task: JotTask, val first: Boolean, val last: Boolean) : JotRow {
        // Built once per row; the list asks for keys on every measure pass.
        override val key: String = "done_${task.id}"
    }
}

/** Which sections a list shows. The cover screen shows [All]; unfolded splits into two columns. */
internal enum class JotColumn { All, Timed, Untimed }

/**
 * Rows for one list, ordered bottom to top, because the lists are laid out in reverse so that
 * they stay anchored to the capture bar. Empty sections produce no rows at all.
 */
internal fun JotBoardModel.rows(
    column: JotColumn,
    showDone: Boolean,
    alwaysLabelToday: Boolean = false,
): List<JotRow> {
    val top = ArrayList<JotRow>()
    val showTimed = column != JotColumn.Untimed
    val showUntimed = column != JotColumn.Timed

    val columnPinned = when (column) {
        JotColumn.All -> pinned
        JotColumn.Timed -> emptyList()
        JotColumn.Untimed -> untimedPinned
    }
    top.addSection("pinned", "Pinned", columnPinned, labelled = true)

    if (showTimed) {
        val timedTasks = if (column == JotColumn.Timed) timed else scheduled
        top.addSection("scheduled", "Scheduled", timedTasks, labelled = true)
    }
    if (showUntimed) {
        top.addSection("morning", "Morning", morning, labelled = true)
        // On its own this section needs no title; it gets one alongside other sections or on unfolded split view.
        top.addSection("today", "Today", today, labelled = alwaysLabelToday || top.isNotEmpty())
    }
    if (showUntimed && completed.isNotEmpty()) {
        top += JotRow.DoneHeader(completed.size, showDone)
        if (showDone) {
            completed.forEachIndexed { i, task ->
                top += JotRow.Completed(task, first = i == 0, last = i == completed.lastIndex)
            }
        }
    }
    top.reverse()
    return top
}

private fun MutableList<JotRow>.addSection(
    key: String,
    title: String,
    tasks: List<JotTask>,
    labelled: Boolean,
) {
    if (tasks.isEmpty()) return
    if (labelled) add(JotRow.Section("section_$key", title))
    tasks.forEachIndexed { i, task ->
        add(JotRow.Active(task, first = i == 0, last = i == tasks.lastIndex))
    }
}

/** A time the user picked that is not yet committed to a task. */
internal sealed interface JotDraftTime {
    fun resolve(nowMillis: Long): JotSchedule

    /** Counted from the moment the jot is saved, not from when the chip was tapped. */
    data class In(val minutes: Int) : JotDraftTime {
        override fun resolve(nowMillis: Long) = JotSchedule(nowMillis + minutes * 60_000L)
    }

    data class At(val schedule: JotSchedule) : JotDraftTime {
        override fun resolve(nowMillis: Long) = schedule
    }
}

/**
 * @param bucket the list a new jot scheduled with this preset goes to.
 */
internal enum class JotQuickTime(val label: String, val bucket: JotBucket) {
    In15("15 min", JotBucket.Now),
    In30("30 min", JotBucket.Now),
    In1h("1 hour", JotBucket.Now);

    fun draftTime(): JotDraftTime = when (this) {
        In15 -> JotDraftTime.In(15)
        In30 -> JotDraftTime.In(30)
        In1h -> JotDraftTime.In(60)
    }
}

@Immutable
internal data class JotScheduleRequest(
    val taskId: String,
    val schedule: JotSchedule?,
    val alarm: Boolean,
    val promptText: String,
)

@Immutable
internal data class JotWorldTimePickRequest(
    val taskId: String,
    val initialMillis: Long?,
    val initialZoneId: String?,
    val promptText: String,
    val alarm: Boolean,
)

/**
 * Owns the board's transient UI state and every write to [JotBoardRepository], so rows and bars
 * can stay stateless and share one stable reference.
 */
@Stable
internal class JotBoardController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val haptics: HapticFeedback,
    private val snackbar: SnackbarHostState,
) {
    var editDraft by mutableStateOf<JotEditDraft?>(null)
        private set

    /** True when the currently edited jot originated from the left-hand Timeline pane. */
    var editingFromTimed by mutableStateOf(false)
        private set

    /** Cover screen timeline expansion (used when 5+ alerts are scheduled this week). */
    var timelineExpanded by mutableStateOf(false)
        private set

    /** The row whose quick-schedule strip is open. At most one at a time. */
    var expandedTaskId by mutableStateOf<String?>(null)
        private set

    /** The row whose swipe-left action tray (Archive / Delete) is revealed. At most one at a time. */
    var swipedTaskId by mutableStateOf<String?>(null)
        private set

    var archiveSheetOpen by mutableStateOf(false)
        private set

    var archiveInitialTab by mutableStateOf<JotVaultTab?>(null)
        private set

    var scheduleRequest by mutableStateOf<JotScheduleRequest?>(null)
        private set

    var worldTimePickRequest by mutableStateOf<JotWorldTimePickRequest?>(null)
        private set

    var showDone by mutableStateOf(false)
        private set

    /** Checked off but still shown, so the tick is visible before the row leaves. */
    var completingIds by mutableStateOf(emptySet<String>())
        private set

    /** A freshly added or moved task that its list should bring into view. */
    var revealTaskId by mutableStateOf<String?>(null)
        private set

    fun toggleTimelineExpanded() {
        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
        swipedTaskId = null
        expandedTaskId = null
        timelineExpanded = !timelineExpanded
    }

    fun updateTimelineExpanded(expanded: Boolean) {
        if (timelineExpanded == expanded) return
        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
        swipedTaskId = null
        expandedTaskId = null
        timelineExpanded = expanded
    }

    /** Leaving the home screen folds the timeline again, without the feedback of a tap. */
    fun resetTimeline() {
        timelineExpanded = false
    }

    fun openSwipe(taskId: String) {
        expandedTaskId = null
        swipedTaskId = taskId
    }

    fun closeSwipe() {
        swipedTaskId = null
    }

    fun openArchive(initialTab: JotVaultTab? = null) {
        expandedTaskId = null
        swipedTaskId = null
        archiveInitialTab = initialTab
        archiveSheetOpen = true
    }

    fun closeArchive() {
        archiveSheetOpen = false
    }

    fun editFromVault(task: JotTask) {
        archiveSheetOpen = false
        edit(task)
    }

    fun add(
        text: String,
        bucket: JotBucket,
        schedule: JotSchedule?,
        tier: JotAlertTier,
    ) {
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        expandedTaskId = null
        swipedTaskId = null
        val task = JotBoardRepository.addTask(
            context = context,
            text = text,
            bucket = bucket,
            alertTier = tier,
            schedule = schedule,
        )
        if (task.waitsInUpcoming()) {
            notifyHiddenBeyondWeek(task)
        } else {
            revealTaskId = task.id
        }
    }

    fun consumeReveal(taskId: String) {
        if (revealTaskId == taskId) revealTaskId = null
    }

    fun complete(task: JotTask) {
        if (task.id in completingIds) return
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        if (expandedTaskId == task.id) expandedTaskId = null
        if (swipedTaskId == task.id) swipedTaskId = null
        completingIds = completingIds + task.id
        scope.launch {
            delay(COMPLETE_HOLD_MS)
            // flushPendingCompletions() may already have committed it.
            if (task.id !in completingIds) return@launch
            completingIds = completingIds - task.id
            val before = JotBoardRepository.getTask(context, task.id) ?: return@launch
            val after = JotBoardRepository.markCompleted(context, task.id) ?: return@launch
            val next = after.schedule?.takeIf { !after.isCompleted }
            if (next == null) {
                showUndo("Done · ${task.text.oneLine()}") {
                    JotBoardRepository.toggleComplete(context, task.id)
                }
            } else {
                val label = JotScheduleLabels.whenLabel(
                    next, System.currentTimeMillis(), DateFormat.is24HourFormat(context),
                )
                showUndo("Done · ${task.text.oneLine()} · Next $label") {
                    JotBoardRepository.undoOccurrence(context, before)
                }
            }
        }
    }

    /** Commits ticks that were still waiting out their hold when the board left composition. */
    fun flushPendingCompletions() {
        val pending = completingIds
        if (pending.isEmpty()) return
        completingIds = emptySet()
        pending.forEach { JotBoardRepository.markCompleted(context, it) }
    }

    fun restore(task: JotTask) {
        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
        if (task.isCompleted) JotBoardRepository.toggleComplete(context, task.id)
    }

    fun archive(task: JotTask) {
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        if (editDraft?.id == task.id) editDraft = null
        if (expandedTaskId == task.id) expandedTaskId = null
        if (swipedTaskId == task.id) swipedTaskId = null
        val archived = JotBoardRepository.archiveTask(context, task.id) ?: return
        showUndo("Archived · ${archived.text.oneLine()}") {
            JotBoardRepository.restoreTask(context, archived)
        }
    }

    fun unarchive(task: JotTask) {
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        val restored = JotBoardRepository.unarchiveTask(context, task.id) ?: return
        revealTaskId = restored.id
        showUndo("Moved to home · ${restored.text.oneLine()}") {
            JotBoardRepository.archiveTask(context, restored.id)
        }
    }

    fun deleteArchived(task: JotTask) {
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        val removed = JotBoardRepository.deleteArchivedTask(context, task.id) ?: return
        showUndo("Deleted · ${removed.text.oneLine()}") {
            JotBoardRepository.restoreArchivedTask(context, removed)
        }
    }

    fun delete(task: JotTask) {
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        if (editDraft?.id == task.id) editDraft = null
        if (expandedTaskId == task.id) expandedTaskId = null
        if (swipedTaskId == task.id) swipedTaskId = null
        // The editor also opens jots from the archive.
        val removed = JotBoardRepository.deleteTask(context, task.id) ?: return deleteArchived(task)
        showUndo("Deleted · ${removed.text.oneLine()}") {
            JotBoardRepository.restoreTask(context, removed)
        }
    }

    fun togglePin(task: JotTask) {
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        if (swipedTaskId == task.id) swipedTaskId = null
        JotBoardRepository.togglePin(context, task.id)
        val updated = JotBoardRepository.getTask(context, task.id) ?: return
        when {
            updated.waitsInUpcoming() -> notifyHiddenBeyondWeek(updated)
            // Unpinning a reminder lets the Cover timeline fold it away again, so do not chase it.
            updated.pinned || !updated.hasActiveTrigger -> revealTaskId = task.id
        }
    }

    /** A row was picked up to be dragged. */
    fun beginReorder() {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        expandedTaskId = null
        swipedTaskId = null
    }

    fun reorderStep() = haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)

    /** @param ids one untimed section from top to bottom. */
    fun reorder(ids: List<String>) {
        // The Pinned card has its newest jot on top, the lists below have it at the bottom.
        val newestFirst = ids.firstOrNull()?.let { JotBoardRepository.getTask(context, it) }?.pinned == true
        JotBoardRepository.reorder(context, if (newestFirst) ids.asReversed() else ids)
    }

    fun edit(task: JotTask, fromTimed: Boolean = task.hasActiveTrigger) {
        expandedTaskId = null
        swipedTaskId = null
        editingFromTimed = fromTimed
        editDraft = JotEditDraft(task)
    }

    fun dismissEdit() {
        editDraft = null
    }

    /** Writes what the editor changed. It stays open: this also runs when it is merely left. */
    fun commitEdit(base: JotTask, edited: JotTask): JotTask? {
        val saved = JotBoardRepository.saveEdit(context, base, edited) ?: return null
        if (saved.hasActiveTrigger && (saved.schedule != base.schedule || saved.pinned != base.pinned)) {
            if (saved.waitsInUpcoming()) {
                notifyHiddenBeyondWeek(saved)
            } else {
                revealTaskId = saved.id
            }
        }
        return saved
    }

    fun previewAlarm(task: JotTask) {
        editDraft = null
        JotAlarmScheduler.launchAlarmNowForTest(context, task)
    }

    fun toggleQuickSchedule(task: JotTask) {
        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
        swipedTaskId = null
        expandedTaskId = if (expandedTaskId == task.id) null else task.id
    }

    /**
     * One-tap schedule from a row's strip. "15 min" on a repeating jot means this once: it rings
     * then, and the series stays where it is.
     */
    fun schedule(task: JotTask, preset: JotQuickTime, alarm: Boolean) {
        val at = preset.draftTime().resolve(System.currentTimeMillis())
        if (task.repeat == null) {
            val moved = task.movedTo(at.dueAt)
                .copy(remindBeforeMinutes = 0, sourceCity = null, sourceZoneId = null)
            applySchedule(task, moved, alarm)
        } else {
            applySchedule(task, task.copy(snoozedUntil = at.dueAt), alarm)
        }
    }

    /** Switches an already scheduled task between nudge and full-screen alarm. */
    fun setAlarm(task: JotTask, alarm: Boolean) {
        if (task.dueAt == null) return
        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
        JotBoardRepository.updateTask(
            context,
            task.copy(alertTier = if (alarm) JotAlertTier.Alarm else JotAlertTier.Nudge),
        )
    }

    fun clearSchedule(task: JotTask) {
        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
        expandedTaskId = null
        JotBoardRepository.updateTask(context, task.withoutSchedule())
    }

    fun requestSchedule(task: JotTask, alarm: Boolean) {
        scheduleRequest = JotScheduleRequest(task.id, task.schedule, alarm, task.text)
    }

    fun dismissSchedule() {
        scheduleRequest = null
    }

    /** @param schedule null clears it. */
    fun confirmSchedule(schedule: JotSchedule?, alarm: Boolean) {
        val request = scheduleRequest ?: return
        scheduleRequest = null
        val task = JotBoardRepository.getTask(context, request.taskId) ?: return
        if (schedule == null) clearSchedule(task) else applySchedule(task, task.withSchedule(schedule), alarm)
    }

    fun requestWorldTimePick(task: JotTask, alarm: Boolean) {
        worldTimePickRequest = JotWorldTimePickRequest(
            taskId = task.id,
            initialMillis = task.dueAt,
            initialZoneId = task.sourceZoneId,
            promptText = task.text,
            alarm = alarm,
        )
    }

    fun dismissWorldTimePick() {
        worldTimePickRequest = null
    }

    fun confirmWorldTimePick(result: JotWorldClockBridge.WorldTimePickResult) {
        val request = worldTimePickRequest ?: return
        worldTimePickRequest = null
        val task = JotBoardRepository.getTask(context, request.taskId) ?: return
        applySchedule(
            task = task,
            scheduled = task.movedTo(result.epochMs).copy(
                sourceCity = result.cityName,
                sourceZoneId = result.zoneId,
            ),
            alarm = request.alarm || task.alertTier != JotAlertTier.Nudge,
        )
    }

    fun toggleShowDone() {
        showDone = !showDone
    }

    fun clearDone() {
        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
        showDone = false
        JotBoardRepository.clearCompleted(context)
    }

    private fun applySchedule(task: JotTask, scheduled: JotTask, alarm: Boolean) {
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        expandedTaskId = null
        val updated = scheduled.copy(alertTier = if (alarm) JotAlertTier.Alarm else JotAlertTier.Nudge)
        JotBoardRepository.updateTask(context, updated)
        val moved = updated.dueAt != task.dueAt
        if (moved && updated.waitsInUpcoming()) {
            notifyHiddenBeyondWeek(updated)
        } else if (updated.hasActiveTrigger) {
            revealTaskId = updated.id
        }
    }

    private fun notifyHiddenBeyondWeek(task: JotTask) {
        val due = task.dueAt ?: return
        val formatted = JotTimeParser.formatShortTime(due)
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(
                message = "Saved for $formatted · Appears 1 week before",
                actionLabel = "View",
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) {
                openArchive(JotVaultTab.Upcoming)
            }
        }
    }

    private fun showUndo(message: String, onUndo: () -> Unit) {
        scope.launch {
            // Replace rather than queue, so ticking off several jots never backs up snackbars.
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(
                message = message,
                actionLabel = "Undo",
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) onUndo()
        }
    }

    private fun String.oneLine(): String = replace('\n', ' ').trim()

    private companion object {
        const val COMPLETE_HOLD_MS = 240L
    }
}
