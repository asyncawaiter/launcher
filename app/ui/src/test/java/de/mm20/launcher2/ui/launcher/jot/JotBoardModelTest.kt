package de.mm20.launcher2.ui.launcher.jot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class JotBoardModelTest {

    @Test
    fun pinScheduledTaskMovesToPinnedTopAndKeepsArmedState() {
        val now = 1_760_000_000_000L
        val soon = JotTask(
            id = "soon",
            text = "Wake up ani",
            dueAt = now + 20 * 60_000L,
            alertTier = JotAlertTier.Nudge,
        )
        val laterPinned = JotTask(
            id = "later",
            text = "Fgvv",
            pinned = true,
            dueAt = now + 13 * 3600_000L,
            alertTier = JotAlertTier.Alarm,
        )
        val untimed = JotTask(
            id = "today",
            text = "Spa booking",
            bucket = JotBucket.Now,
        )

        val model = JotBoardModel.from(listOf(soon, laterPinned, untimed))

        assertEquals(listOf("later"), model.pinned.map { it.id })
        assertEquals(listOf("soon"), model.scheduled.map { it.id })
        assertEquals(listOf("soon", "later"), model.timed.map { it.id })
        assertTrue(model.untimedPinned.isEmpty())
        assertEquals(listOf("today"), model.today.map { it.id })
        assertEquals("soon", model.nextAlert?.id)
        assertTrue(model.hasArmedAlarm)
        assertTrue(model.hasArmedNudge)

        // Timed column includes all armed reminders sorted by due time (including pinned ones).
        val timedVisual = model.rows(JotColumn.Timed, showDone = false).reversed()
        assertEquals("Scheduled", (timedVisual[0] as JotRow.Section).title)
        assertEquals("soon", (timedVisual[1] as JotRow.Active).task.id)
        assertEquals("later", (timedVisual[2] as JotRow.Active).task.id)

        // rows() returns bottom-to-top order for reverseLayout = true, so last() is visually topmost.
        val visualTopToBottom = model.rows(JotColumn.All, showDone = false).reversed()
        assertEquals("Pinned", (visualTopToBottom[0] as JotRow.Section).title)
        assertEquals("later", (visualTopToBottom[1] as JotRow.Active).task.id)
        assertEquals("Scheduled", (visualTopToBottom[2] as JotRow.Section).title)
        assertEquals("soon", (visualTopToBottom[3] as JotRow.Active).task.id)
        assertEquals("Today", (visualTopToBottom[4] as JotRow.Section).title)
        assertEquals("today", (visualTopToBottom[5] as JotRow.Active).task.id)
    }

    @Test
    fun pinUntimedTaskMovesAboveScheduledOnCover() {
        val now = 1_760_000_000_000L
        val scheduled = JotTask(
            id = "sched",
            text = "Wake up",
            dueAt = now + 30 * 60_000L,
            alertTier = JotAlertTier.Nudge,
        )
        val pinnedToday = JotTask(
            id = "pin_today",
            text = "Spa booking",
            pinned = true,
            bucket = JotBucket.Now,
        )

        val model = JotBoardModel.from(listOf(scheduled, pinnedToday))
        val visualTopToBottom = model.rows(JotColumn.All, showDone = false).reversed()

        assertEquals("Pinned", (visualTopToBottom[0] as JotRow.Section).title)
        assertEquals("pin_today", (visualTopToBottom[1] as JotRow.Active).task.id)
        assertEquals("Scheduled", (visualTopToBottom[2] as JotRow.Section).title)
        assertEquals("sched", (visualTopToBottom[3] as JotRow.Active).task.id)
    }

    @Test
    fun unfoldedColumnsSplitPinnedAndAlwaysLabelTodayWhenRequested() {
        val now = 1_760_000_000_000L
        val scheduled = JotTask(
            id = "sched",
            text = "Call",
            dueAt = now + 60 * 60_000L,
            alertTier = JotAlertTier.Alarm,
        )
        val today = JotTask(
            id = "today",
            text = "Spa booking",
            bucket = JotBucket.Now,
        )

        val model = JotBoardModel.from(listOf(scheduled, today))
        val untimedVisual = model.rows(
            column = JotColumn.Untimed,
            showDone = false,
            alwaysLabelToday = true,
        ).reversed()

        assertEquals("Today", (untimedVisual[0] as JotRow.Section).title)
        assertEquals("today", (untimedVisual[1] as JotRow.Active).task.id)
    }

    @Test
    fun archivedTasksAreExcludedFromActiveBoardSections() {
        val archived = JotTask(
            id = "arch",
            text = "Old note",
            pinned = true,
            archivedAt = 1_760_000_000_000L,
        )
        val model = JotBoardModel.from(listOf(archived))
        assertTrue(model.pinned.isEmpty())
        assertTrue(model.scheduled.isEmpty())
        assertTrue(model.today.isEmpty())
        assertFalse(archived.hasActiveTrigger)
    }

    @Test
    fun quickTimePresetsAre15Min30MinAnd1HourOnly() {
        assertEquals(
            listOf("15 min", "30 min", "1 hour"),
            JotQuickTime.entries.map { it.label },
        )
        assertEquals(
            listOf(JotDraftTime.In(15), JotDraftTime.In(30), JotDraftTime.In(60)),
            JotQuickTime.entries.map { it.draftTime() },
        )
    }

    @Test
    fun localDueSummaryIsSeparateFromWorldZoneTag() {
        val kolkata = ZoneId.of("Asia/Kolkata")
        val now = ZonedDateTime.of(2026, 12, 18, 16, 32, 0, 0, kolkata).toInstant().toEpochMilli()
        val due = ZonedDateTime.of(2026, 12, 19, 5, 51, 0, 0, kolkata).toInstant().toEpochMilli()

        val local = JotTimeParser.formatLocalDueSummary(
            targetMillis = due,
            nowMillis = now,
            twentyFourHours = true,
            localZone = kolkata,
        )
        val world = JotWorldClockBridge.formatSourceZoneTag(
            dueAt = due,
            sourceCity = "Toronto",
            sourceZoneId = "America/Toronto",
            twentyFourHours = true,
            localZone = kolkata,
        )

        assertEquals("Tmrw 05:51 · in 13h 19m", local)
        assertEquals("19:21 Toronto", world)
    }

    @Test
    fun rollingOneWeekWindowHidesFarRemindersUntilTheyEnterTheWeek() {
        val kolkata = ZoneId.of("Asia/Kolkata")
        val day0 = ZonedDateTime.of(2026, 12, 18, 10, 0, 0, 0, kolkata).toInstant().toEpochMilli()
        val day1 = ZonedDateTime.of(2026, 12, 19, 10, 0, 0, 0, kolkata).toInstant().toEpochMilli()

        val untimedOld = JotTask(
            id = "untimed",
            text = "Spa booking 14th feb",
            createdAt = day0 - 30L * 86_400_000L,
            bucket = JotBucket.Now,
        )
        val withinWeek = JotTask(
            id = "within_week",
            text = "Dentist",
            dueAt = ZonedDateTime.of(2026, 12, 25, 18, 0, 0, 0, kolkata).toInstant().toEpochMilli(),
            alertTier = JotAlertTier.Nudge,
        )
        val day8Task = JotTask(
            id = "day_8",
            text = "Renew passport",
            dueAt = ZonedDateTime.of(2026, 12, 26, 9, 0, 0, 0, kolkata).toInstant().toEpochMilli(),
            alertTier = JotAlertTier.Alarm,
        )
        val farPinned = JotTask(
            id = "far_pinned",
            text = "Tax filing",
            pinned = true,
            dueAt = ZonedDateTime.of(2027, 1, 15, 10, 0, 0, 0, kolkata).toInstant().toEpochMilli(),
            alertTier = JotAlertTier.Alarm,
        )

        val modelDay0 = JotBoardModel.from(
            tasks = listOf(untimedOld, withinWeek, day8Task, farPinned),
            nowMillis = day0,
            zone = kolkata,
        )
        assertEquals(listOf("within_week"), modelDay0.scheduled.map { it.id })
        assertEquals(listOf("untimed"), modelDay0.today.map { it.id })
        // A pin keeps a jot on Home however far off it is, in its place on the timeline.
        assertEquals(listOf("far_pinned"), modelDay0.pinned.map { it.id })
        assertEquals(listOf("within_week", "far_pinned"), modelDay0.timed.map { it.id })
        assertEquals(listOf("day_8"), modelDay0.upcoming.map { it.id })
        // Permissions still stay gated because an upcoming full-screen alarm is armed.
        assertTrue(modelDay0.hasArmedAlarm)
        assertTrue(modelDay0.hasArmedNudge)
        assertEquals("within_week", modelDay0.nextAlert?.id)

        // One day later, Dec 26 enters the 7-day rolling window and surfaces on Home automatically.
        val modelDay1 = JotBoardModel.from(
            tasks = listOf(untimedOld, withinWeek, day8Task, farPinned),
            nowMillis = day1,
            zone = kolkata,
        )
        assertEquals(listOf("within_week", "day_8"), modelDay1.scheduled.map { it.id })
        assertTrue(modelDay1.upcoming.isEmpty())
    }

    @Test
    fun collapsedCoverTimelineNeverHidesPinnedJots() {
        val now = 1_760_000_000_000L
        fun timed(count: Int, pinned: Set<Int>) = JotBoardModel.from(
            tasks = (1..count).map {
                JotTask(
                    id = "$it",
                    text = "$it",
                    pinned = it in pinned,
                    dueAt = now + it * 3600_000L,
                    alertTier = JotAlertTier.Nudge,
                )
            },
            nowMillis = now,
        ).coverTimed.map { it.id }

        assertEquals(listOf("1", "2", "3", "4"), timed(4, emptySet()))
        assertEquals(listOf("1", "2", "3"), timed(6, emptySet()))
        assertEquals(listOf("1", "2", "3", "5"), timed(6, setOf(2, 5)))
    }

    @Test
    fun swipeSettlesByDistanceOrFlick() {
        assertEquals(JotSwipeEnd.Pin, jotSwipeEnd(offset = 80f, velocity = 0f))
        assertEquals(JotSwipeEnd.Pin, jotSwipeEnd(offset = 40f, velocity = 900f))
        assertEquals(JotSwipeEnd.Rest, jotSwipeEnd(offset = 10f, velocity = 900f))
        assertEquals(JotSwipeEnd.Rest, jotSwipeEnd(offset = 80f, velocity = -900f))
        assertEquals(JotSwipeEnd.Tray, jotSwipeEnd(offset = -60f, velocity = 0f))
        assertEquals(JotSwipeEnd.Tray, jotSwipeEnd(offset = -10f, velocity = -900f))
        assertEquals(JotSwipeEnd.Rest, jotSwipeEnd(offset = -30f, velocity = 0f))
        assertEquals(JotSwipeEnd.Rest, jotSwipeEnd(offset = -100f, velocity = 900f))
    }

    @Test
    fun fourOrMorePinnedUntimedJotsStayInSingleUntimedPinnedList() {
        val now = 1_760_000_000_000L
        val pins = (1..5).map { i ->
            JotTask(
                id = "p$i",
                text = "Pinned $i",
                pinned = true,
                createdAt = now + i * 1000L,
            )
        }
        val model = JotBoardModel.from(pins, nowMillis = now + 10_000L)
        assertEquals(5, model.untimedPinned.size)
        assertTrue(model.today.isEmpty())
        assertTrue(model.timed.isEmpty())
    }

    @Test
    fun timelinePartsFormatTodayTomorrowAndWeekdayWithoutEllipsis() {
        val zone = ZoneId.of("America/Toronto")
        val now = ZonedDateTime.of(2026, 12, 22, 13, 8, 0, 0, zone).toInstant().toEpochMilli()
        val sameDay = ZonedDateTime.of(2026, 12, 22, 13, 45, 0, 0, zone).toInstant().toEpochMilli()
        val tmrw = ZonedDateTime.of(2026, 12, 23, 2, 30, 0, 0, zone).toInstant().toEpochMilli()
        val thu = ZonedDateTime.of(2026, 12, 24, 9, 0, 0, 0, zone).toInstant().toEpochMilli()

        val p1 = JotTimeParser.formatTimelineParts(sameDay, now, zone, twentyFourHours = true)
        val p2 = JotTimeParser.formatTimelineParts(tmrw, now, zone, twentyFourHours = true)
        val p3 = JotTimeParser.formatTimelineParts(thu, now, zone, twentyFourHours = true)

        assertEquals("Today" to "13:45", p1)
        assertEquals("Tmrw" to "02:30", p2)
        assertEquals("Thu" to "09:00", p3)
    }
}
