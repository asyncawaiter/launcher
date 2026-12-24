package de.mm20.launcher2.ui.launcher.jot

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange

@Stable
internal class JotChecklistDraftItem(item: JotChecklistItem) {
    val id = item.id
    val text = TextFieldState(item.text)
    var done by mutableStateOf(item.done)

    fun toItem() = JotChecklistItem(id, text.text.toString(), done)
}

/**
 * One jot while it is being edited. It outlives the view that shows it, so folding or unfolding
 * mid-sentence loses nothing, and [commit] writes only what was changed here.
 */
@Stable
internal class JotEditDraft(task: JotTask) {
    /** What the last [commit] wrote, or the jot as it was opened. */
    var base = task
        private set

    val id = task.id
    val isArchived = task.isArchived
    val snoozedUntil = task.snoozedUntil

    val title = TextFieldState(task.text)
    val note = TextFieldState(task.note.orEmpty())
    val items = mutableStateListOf<JotChecklistDraftItem>().apply { addAll(task.checklist.map(::JotChecklistDraftItem)) }
    var bucket by mutableStateOf(task.bucket)
    var pinned by mutableStateOf(task.pinned)
    var tier by mutableStateOf(task.alertTier)
        private set
    var schedule by mutableStateOf(task.schedule)
        private set

    /** The checklist item that should take the cursor next. */
    var focusItemId by mutableStateOf<String?>(null)

    /** Deleted or archived: there is nothing left to save. */
    var isSettled = false

    /** A date always comes with at least a nudge; without one it would never be heard from. */
    fun schedule(next: JotSchedule?, alarm: Boolean) {
        schedule = next
        tier = when {
            next == null -> JotAlertTier.Passive
            alarm -> JotAlertTier.Alarm
            else -> JotAlertTier.Nudge
        }
    }

    /** "15 min" means exactly then, so an early reminder is dropped. */
    fun remindAt(millis: Long) {
        val moved = edited().movedTo(millis).copy(sourceCity = null, sourceZoneId = null, remindBeforeMinutes = 0)
        schedule(moved.schedule, alarm = tier == JotAlertTier.Alarm)
    }

    /** As everywhere else, a jot that had no reminder yet becomes an alarm. */
    fun remindAt(picked: JotWorldClockBridge.WorldTimePickResult) {
        val moved = edited().movedTo(picked.epochMs)
            .copy(sourceCity = picked.cityName, sourceZoneId = picked.zoneId)
        schedule(moved.schedule, alarm = tier != JotAlertTier.Nudge)
    }

    fun addItem(text: String = "") {
        val item = JotChecklistDraftItem(JotChecklistItem(text = text))
        items += item
        focusItemId = item.id
    }

    /** Return starts the next item, and a pasted list becomes one item per line. */
    fun splitItem(item: JotChecklistDraftItem) {
        val text = item.text.text.toString()
        val lines = text.split('\n')
        if (lines.size < 2) return
        val column = (item.text.selection.end - text.lastIndexOf('\n') - 1).coerceIn(0, lines.last().length)
        item.text.setTextAndPlaceCursorAtEnd(lines.first())
        if (lines.all { it.isBlank() }) return
        val added = lines.drop(1)
            .filterIndexed { index, line -> index == lines.size - 2 || line.isNotBlank() }
            .map { JotChecklistDraftItem(JotChecklistItem(text = it)) }
        items.addAll(items.indexOf(item) + 1, added)
        added.last().text.edit { selection = TextRange(column) }
        focusItemId = added.last().id
    }

    /** @param focusPrevious puts the cursor on the item above, as deleting backwards does. */
    fun removeItem(item: JotChecklistDraftItem, focusPrevious: Boolean = false) {
        val index = items.indexOf(item)
        if (index < 0) return
        items.removeAt(index)
        if (focusPrevious) focusItemId = items.getOrNull(index - 1)?.id
    }

    fun moveItem(item: JotChecklistDraftItem, by: Int): Boolean {
        val from = items.indexOf(item)
        val to = from + by
        if (from < 0 || to !in items.indices) return false
        items.add(to, items.removeAt(from))
        return true
    }

    fun noteToChecklist() {
        items += JotNotes.toChecklist(note.text.toString()).map(::JotChecklistDraftItem)
        note.setTextAndPlaceCursorAtEnd("")
    }

    fun checklistToNote() {
        val lines = JotNotes.toNote(JotNotes.tidy(items.map { it.toItem() }))
        val before = note.text.toString().trimEnd()
        note.setTextAndPlaceCursorAtEnd(if (before.isEmpty()) lines else "$before\n$lines")
        items.clear()
    }

    fun edited(): JotTask {
        val titleText = title.text.toString()
        val noteText = note.text.toString()
        val checklist = items.map { it.toItem() }
        return base.withSchedule(schedule).copy(
            // A jot without a title would vanish from the board, so an emptied one keeps its old title.
            text = if (titleText.isBlank() || titleText == base.text) base.text else titleText.trim(),
            note = if (noteText == base.note.orEmpty()) base.note else noteText.trimEnd().ifBlank { null },
            checklist = if (checklist == base.checklist) checklist else JotNotes.tidy(checklist),
            bucket = bucket,
            pinned = pinned,
            alertTier = tier,
        )
    }

    /** @param save returns null when the jot no longer exists. */
    fun commit(save: (base: JotTask, edited: JotTask) -> JotTask?) {
        if (isSettled) return
        val edited = edited()
        if (edited == base) return
        // Diffing the next save against what was typed, not against what the store made of it,
        // keeps a change that arrived from another device in between.
        if (save(base, edited) == null) isSettled = true else base = edited
    }
}
