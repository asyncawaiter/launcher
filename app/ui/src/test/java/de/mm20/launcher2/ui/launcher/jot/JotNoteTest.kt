package de.mm20.launcher2.ui.launcher.jot

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import de.mm20.launcher2.ui.launcher.search.rank.HiddenText
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JotNoteTest {
    private fun urls(text: String) = JotNotes.links(text).map { it.url }

    // region Links

    @Test
    fun linksLeaveThePunctuationAroundThemAlone() {
        assertEquals(listOf("https://a.com/x"), urls("See https://a.com/x."))
        assertEquals(listOf("https://a.com/x?q=1&b=2#c"), urls("(https://a.com/x?q=1&b=2#c), ok"))
        assertEquals(listOf("https://en.wikipedia.org/wiki/Jot_(app)"), urls("https://en.wikipedia.org/wiki/Jot_(app)"))
        assertEquals(listOf("https://www.a.com"), urls("www.a.com!"))
        assertEquals(listOf("HTTP://A.com", "https://b.com"), urls("HTTP://A.com\nhttps://b.com"))
        assertEquals(emptyList<String>(), urls("https:// me@www.a.com 3.14 a.b"))
    }

    @Test
    fun linkRangesCoverTheAddressOnly() {
        val text = "Go to https://a.com, now"
        val link = JotNotes.links(text).single()
        assertEquals("https://a.com", text.substring(link.start, link.end))
    }

    // endregion

    // region Checklist

    @Test
    fun noteAndChecklistConvertBothWays() {
        val items = JotNotes.toChecklist("Milk\n\n- Eggs\n* [x] Bread\n[ ] Tea")
        assertEquals(listOf("Milk" to false, "Eggs" to false, "Bread" to true, "Tea" to false), items.map { it.text to it.done })
        val again = JotNotes.toChecklist(JotNotes.toNote(items))
        assertEquals(items.map { it.text to it.done }, again.map { it.text to it.done })
    }

    @Test
    fun tidyDropsBlanksAndSplitsLines() {
        val tidy = JotNotes.tidy(listOf(JotChecklistItem("1", "  "), JotChecklistItem("2", " a \nb", done = true)))
        assertEquals(listOf("a", "b"), tidy.map { it.text })
        assertEquals("2", tidy.first().id)
    }

    // endregion

    // region Search

    private val trip = JotTask(
        text = "Trip",
        note = "Book the hotel\nhttps://example.com/booking",
        checklist = listOf(JotChecklistItem("1", "Renew passport")),
    )

    @Test
    fun searchLooksInsideNotesAndChecklists() {
        listOf("trip", "HOTEL", "example.com", "passport").forEach { assertTrue(it, trip.matches(it)) }
        assertFalse(trip.matches("visa"))
        assertTrue(HiddenText.mentions("booking", trip.detailLines.joinToString("\n")))
        assertTrue(HiddenText.mentions("trip passport", (trip.detailLines + trip.text).joinToString("\n")))
    }

    @Test
    fun theExcerptExplainsWhyAJotWasFound() {
        assertNull(trip.excerpt("trip"))
        assertNull(trip.excerpt(""))
        assertNull(trip.excerpt("visa"))
        assertEquals("Renew passport", trip.excerpt("trip passport"))
        assertEquals("Book the hotel", trip.excerpt("the hotel"))
        val long = JotTask(text = "Log", note = (1..100).joinToString(" ") { "w$it" })
        assertEquals("w46 w47 w48 w49 w50 w51 w52 w53 w54 w55 w56 w57", long.excerpt("w50"))
    }

    // endregion

    // region Stored data

    @Test
    fun aBoardFromBeforeTheseFieldsLoadsUnchanged() {
        val old = """{"version":1,"tasks":[
            {"id":"a","text":"Call","createdAt":10,"completedAt":null,"bucket":"Morning","pinned":true,"dueAt":99,
             "alertTier":"Alarm","snoozeCount":2,"sourceCity":"Tokyo","sourceZoneId":"Asia/Tokyo","archivedAt":null,
             "updatedAt":20,"deletedAt":null},
            {"id":"b","text":"Plain","createdAt":11}]}"""
        val tasks = JotBoardRepository.json.decodeFromString<JotBoardSnapshot>(old).tasks
        assertEquals(
            JotTask(
                id = "a", text = "Call", createdAt = 10, bucket = JotBucket.Morning, pinned = true, dueAt = 99,
                alertTier = JotAlertTier.Alarm, snoozeCount = 2, sourceCity = "Tokyo", sourceZoneId = "Asia/Tokyo",
                updatedAt = 20,
            ),
            tasks[0],
        )
        assertEquals("b", tasks[1].id)
        assertTrue(tasks.none { it.hasDetails })
    }

    @Test
    fun everyFieldSurvivesSavingAndLoading() {
        val task = trip.copy(
            dueAt = 1_000, endAt = 2_000, allDay = true, remindBeforeMinutes = 60, snoozedUntil = 900,
            repeat = JotRepeat(JotRepeatUnit.Week, 2, listOf(1, 5), 3), alertTier = JotAlertTier.Nudge,
        )
        val json = JotBoardRepository.json
        val text = json.encodeToString(JotBoardSnapshot(tasks = listOf(task)))
        assertEquals(listOf(task), json.decodeFromString<JotBoardSnapshot>(text).tasks)
    }

    // endregion

    // region Editing

    @Test
    fun savingOnlyWritesWhatWasEdited() {
        val base = trip.copy(id = "t", dueAt = 1_000, alertTier = JotAlertTier.Nudge)
        // Meanwhile the jot was snoozed, pinned and ticked elsewhere.
        val current = base.copy(snoozedUntil = 5_000, pinned = true, note = "From the laptop", updatedAt = 50)
        val merged = mergeJotEdit(base, base.copy(text = "Trip to Goa"), current)
        assertEquals(current.copy(text = "Trip to Goa"), merged)

        val moved = mergeJotEdit(base, base.withSchedule(JotSchedule(9_000)), current)
        assertEquals(9_000L, moved.dueAt)
        assertNull(moved.snoozedUntil)
        assertEquals("From the laptop", moved.note)
    }

    private fun JotEditDraft.saves(): List<JotTask> = buildList { commit { _, edited -> edited.also(::add) } }

    @Test
    fun anUntouchedDraftSavesNothing() {
        assertTrue(JotEditDraft(trip.copy(note = "ends with a blank line\n")).saves().isEmpty())
    }

    @Test
    fun aDraftSavesEachChangeOnce() {
        val draft = JotEditDraft(trip)
        draft.note.setTextAndPlaceCursorAtEnd("New note  ")
        draft.items.first().done = true
        val saved = draft.saves().single()
        assertEquals("New note", saved.note)
        assertTrue(saved.checklist.single().done)
        assertTrue(draft.saves().isEmpty())
    }

    @Test
    fun anEmptiedTitleKeepsTheOldOneAndAnEmptiedNoteIsRemoved() {
        val draft = JotEditDraft(trip)
        draft.title.setTextAndPlaceCursorAtEnd("  ")
        draft.note.setTextAndPlaceCursorAtEnd(" ")
        val saved = draft.saves().single()
        assertEquals("Trip", saved.text)
        assertNull(saved.note)
    }

    @Test
    fun aDraftOfADeletedJotStopsSaving() {
        val draft = JotEditDraft(trip)
        draft.pinned = true
        draft.commit { _, _ -> null }
        assertTrue(draft.isSettled)
        draft.pinned = false
        assertTrue(draft.saves().isEmpty())
    }

    @Test
    fun returnAndPasteMakeNewItems() {
        val draft = JotEditDraft(JotTask(text = "List"))
        draft.addItem()
        val first = draft.items.single()
        first.text.setTextAndPlaceCursorAtEnd("a\nb\n\nc")
        draft.splitItem(first)
        assertEquals(listOf("a", "b", "c"), draft.items.map { it.text.text.toString() })
        assertEquals(draft.items.last().id, draft.focusItemId)

        val last = draft.items.last()
        last.text.setTextAndPlaceCursorAtEnd("c\n")
        draft.splitItem(last)
        assertEquals(4, draft.items.size)
        // The empty item waiting for text is not saved.
        assertEquals(listOf("a", "b", "c"), draft.edited().checklist.map { it.text })

        draft.removeItem(draft.items.last(), focusPrevious = true)
        assertEquals(last.id, draft.focusItemId)
    }

    @Test
    fun itemsMoveWithinTheListOnly() {
        val draft = JotEditDraft(JotTask(text = "L", checklist = listOf(JotChecklistItem("1", "a"), JotChecklistItem("2", "b"))))
        val first = draft.items.first()
        assertFalse(draft.moveItem(first, -1))
        assertTrue(draft.moveItem(first, 1))
        assertEquals(listOf("b", "a"), draft.edited().checklist.map { it.text })
    }

    @Test
    fun convertingAppendsInsteadOfReplacing() {
        val draft = JotEditDraft(trip)
        draft.checklistToNote()
        assertEquals("${trip.note}\n- [ ] Renew passport", draft.edited().note)
        assertTrue(draft.items.isEmpty())
        draft.noteToChecklist()
        assertNull(draft.edited().note)
        assertEquals(3, draft.items.size)
    }

    @Test
    fun aDateAlwaysReminds() {
        val draft = JotEditDraft(trip)
        draft.remindAt(5_000)
        assertEquals(JotAlertTier.Nudge, draft.edited().alertTier)
        draft.schedule(null, alarm = true)
        assertEquals(JotAlertTier.Passive to null, draft.edited().let { it.alertTier to it.dueAt })
    }

    // endregion
}
