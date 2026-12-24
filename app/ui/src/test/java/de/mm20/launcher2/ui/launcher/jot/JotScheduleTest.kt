package de.mm20.launcher2.ui.launcher.jot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class JotScheduleTest {
    private val toronto = ZoneId.of("America/Toronto")
    private val tokyo = ZoneId.of("Asia/Tokyo")

    private fun at(text: String, zone: ZoneId = toronto) = JotScheduleMath.millis(LocalDateTime.parse(text), zone)
    private fun local(millis: Long?, zone: ZoneId = toronto) = JotScheduleMath.localDateTime(millis!!, zone).toString()

    private fun jot(due: String, repeat: JotRepeat? = null, zone: ZoneId = toronto) =
        JotTask(id = "j", text = "Jot", dueAt = at(due, zone), alertTier = JotAlertTier.Nudge, repeat = repeat)

    private fun next(task: JotTask, now: String) =
        local(JotScheduleMath.nextOccurrence(task, at(now), toronto)?.dueAt)

    private fun dates(rule: JotRepeat, from: String, count: Int) =
        generateSequence(LocalDate.parse(from)) { JotScheduleMath.nextDate(rule, it) }.drop(1).take(count).joinToString(" ")

    // region Recurrence

    @Test
    fun simpleUnitsKeepTheClockTime() {
        val now = "2026-12-24T10:00"
        assertEquals("2026-12-25T09:30", next(jot("2026-12-24T09:30", JotRepeat(JotRepeatUnit.Day)), now))
        assertEquals("2026-12-31T09:30", next(jot("2026-12-24T09:30", JotRepeat(JotRepeatUnit.Week)), now))
        assertEquals("2027-01-24T09:30", next(jot("2026-12-24T09:30", JotRepeat(JotRepeatUnit.Month)), now))
        assertEquals("2027-12-24T09:30", next(jot("2026-12-24T09:30", JotRepeat(JotRepeatUnit.Year)), now))
        assertEquals("2026-12-27T09:30", next(jot("2026-12-24T09:30", JotRepeat(JotRepeatUnit.Day, 3)), now))
    }

    @Test
    fun weekdaysSkipTheWeekend() {
        // 2026-12-24 is a Thursday.
        assertEquals("2026-12-25 2026-12-28 2026-12-29", dates(JotRepeat.EveryWeekday, "2026-12-24", 3))
        assertEquals("2026-12-28", dates(JotRepeat.EveryWeekday, "2026-12-26", 1))
    }

    @Test
    fun everyOtherWeekVisitsAllItsDaysBeforeSkippingOne() {
        val rule = JotRepeat(JotRepeatUnit.Week, interval = 2, weekdays = listOf(1, 4))
        assertEquals("2026-12-24 2027-01-04 2027-01-07 2027-01-18", dates(rule, "2026-12-21", 4))
    }

    @Test
    fun monthEndReturnsToItsDayAfterAShortMonth() {
        var task = jot("2027-01-31T09:00", JotRepeat(JotRepeatUnit.Month))
        val seen = List(4) {
            task = JotScheduleMath.nextOccurrence(task, task.dueAt!!, toronto)!!
            local(task.dueAt).take(10)
        }
        assertEquals(listOf("2027-02-28", "2027-03-31", "2027-04-30", "2027-05-31"), seen)
    }

    @Test
    fun leapDayComesBackEveryFourthYear() {
        val rule = JotRepeat(JotRepeatUnit.Year, monthDay = 29)
        assertEquals("2029-02-28 2030-02-28 2031-02-28 2032-02-29", dates(rule, "2028-02-29", 4))
    }

    @Test
    fun clockTimeSurvivesDaylightSavingInTheJotsOwnZone() {
        // Toronto springs forward on 2027-03-14.
        assertEquals(
            "2027-03-14T09:00",
            next(jot("2027-03-13T09:00", JotRepeat(JotRepeatUnit.Day)), "2027-03-13T10:00"),
        )
        // 9:00 in Tokyo stays 9:00 in Tokyo, whatever that is here.
        val abroad = jot("2027-03-13T09:00", JotRepeat(JotRepeatUnit.Day), tokyo).copy(sourceZoneId = tokyo.id)
        val moved = JotScheduleMath.nextOccurrence(abroad, abroad.dueAt!!, toronto)
        assertEquals("2027-03-14T09:00", local(moved?.dueAt, tokyo))
    }

    @Test
    fun missedOccurrencesAreSkippedAndEarlyCompletionMovesOnce() {
        val daily = jot("2026-12-01T09:00", JotRepeat(JotRepeatUnit.Day))
        assertEquals("2026-12-25T09:00", next(daily, "2026-12-24T10:00"))
        assertEquals("2026-12-02T09:00", next(daily, "2026-11-30T10:00"))
    }

    @Test
    fun allDayOccurrenceLaterTodayStillCounts() {
        val task = jot("2026-12-23T09:00", JotRepeat(JotRepeatUnit.Day)).copy(allDay = true)
        // Past 9:00 on the 24th, but the 24th is not over.
        assertEquals("2026-12-24T09:00", next(task, "2026-12-24T15:00"))
    }

    @Test
    fun durationKeepsItsLength() {
        val task = jot("2026-12-24T22:00", JotRepeat(JotRepeatUnit.Week)).copy(endAt = at("2026-12-25T02:00"))
        val moved = JotScheduleMath.nextOccurrence(task, at("2026-12-25T03:00"), toronto)
        assertEquals("2026-12-31T22:00", local(moved?.dueAt))
        assertEquals("2027-01-01T02:00", local(moved?.endAt))
    }

    @Test
    fun brokenRulesStillEnd() {
        val broken = JotRepeat(JotRepeatUnit.Week, interval = 0, weekdays = listOf(0, 9))
        assertEquals("2026-12-31", dates(broken, "2026-12-24", 1))
        assertEquals("2027-01-31", dates(JotRepeat(JotRepeatUnit.Month, -4, monthDay = 77), "2026-12-24", 1))
    }

    // endregion

    // region Completion

    @Test
    fun completingARepeatingJotMovesItOnAndLeavesADoneCopy() {
        val task = jot("2026-12-24T09:00", JotRepeat(JotRepeatUnit.Day)).copy(
            note = "Keep me",
            checklist = listOf(JotChecklistItem("1", "A", done = true), JotChecklistItem("2", "B")),
            pinned = true,
            snoozedUntil = at("2026-12-24T09:30"),
            snoozeCount = 2,
            updatedAt = 5L,
        )
        val now = at("2026-12-24T10:00")
        val (moved, done) = JotScheduleMath.complete(task, now, toronto)

        assertEquals("j", moved.id)
        assertEquals("2026-12-25T09:00", local(moved.dueAt))
        assertFalse(moved.isCompleted)
        assertEquals("Keep me", moved.note)
        assertEquals(listOf(false, false), moved.checklist.map { it.done })
        assertTrue(moved.pinned)
        assertNull(moved.snoozedUntil)
        assertEquals(0, moved.snoozeCount)
        assertTrue(moved.updatedAt > task.updatedAt)

        assertTrue(done!!.isCompleted)
        assertEquals(task.dueAt, done.dueAt)
        assertNull(done.repeat)
        assertFalse(done.pinned)
        assertEquals(task.checklist, done.checklist)
        // The same occurrence finished twice is one copy; the next one is another.
        assertEquals(done.id, JotScheduleMath.complete(task, now + 1, toronto).done?.id)
        assertNotEquals(done.id, JotScheduleMath.complete(moved, now, toronto).done?.id)
    }

    @Test
    fun completingAPlainJotJustFinishesIt() {
        val (task, done) = JotScheduleMath.complete(jot("2026-12-24T09:00"), at("2026-12-24T10:00"), toronto)
        assertTrue(task.isCompleted)
        assertNull(done)
    }

    // endregion

    // region Alerts

    @Test
    fun reminderRingsEarlyAndThenFallsBackToTheDueTime() {
        val task = jot("2026-12-24T12:00").copy(remindBeforeMinutes = 60)
        fun next(now: String) = JotScheduleMath.nextAlertAt(task, at(now))?.let { local(it).takeLast(5) }
        assertEquals("11:00", next("2026-12-24T09:00"))
        assertEquals("11:00", next("2026-12-24T11:01"))
        assertEquals("12:00", next("2026-12-24T11:30"))
        assertNull(next("2026-12-24T12:02"))
    }

    @Test
    fun theDueTimeStillRingsAfterAnEarlyReminder() {
        val task = jot("2026-12-24T12:00").copy(remindBeforeMinutes = 60)
        fun after(task: JotTask, now: String) =
            JotScheduleMath.alertAfterRinging(task, at(now))?.let { local(it).takeLast(5) }
        assertEquals("12:00", after(task, "2026-12-24T11:00"))
        // A snooze that rings before the early reminder leaves both ahead.
        assertEquals("11:00", after(task.copy(snoozedUntil = at("2026-12-24T10:00")), "2026-12-24T10:00"))
        assertNull(after(task, "2026-12-24T12:00"))
        assertNull(after(jot("2026-12-24T12:00"), "2026-12-24T12:00"))
        assertNull(after(task.copy(completedAt = 1L), "2026-12-24T11:00"))
    }

    @Test
    fun everyOfferedLeadIsSubtractedExactly() {
        val now = at("2026-12-20T09:00")
        val leads = JotScheduleLabels.LeadChoices.map { lead ->
            local(JotScheduleMath.nextAlertAt(jot("2026-12-24T12:00").copy(remindBeforeMinutes = lead), now))
        }
        assertEquals(
            listOf("2026-12-24T12:00", "2026-12-24T11:55", "2026-12-24T11:30", "2026-12-24T11:00", "2026-12-23T12:00"),
            leads,
        )
    }

    @Test
    fun aSnoozeComesFirstUntilItIsOver() {
        val task = jot("2026-12-24T12:00").copy(snoozedUntil = at("2026-12-24T12:15"))
        assertEquals("2026-12-24T12:15", local(JotScheduleMath.nextAlertAt(task, at("2026-12-24T12:05"))))
        assertNull(JotScheduleMath.nextAlertAt(task, at("2026-12-24T12:20")))
    }

    @Test
    fun nothingRingsForInactiveJots() {
        val now = at("2026-12-24T09:00")
        val task = jot("2026-12-24T12:00")
        assertNull(JotScheduleMath.nextAlertAt(task.copy(alertTier = JotAlertTier.Passive), now))
        assertNull(JotScheduleMath.nextAlertAt(task.copy(completedAt = now), now))
        assertNull(JotScheduleMath.nextAlertAt(task.copy(archivedAt = now), now))
        assertNull(JotScheduleMath.nextAlertAt(task.copy(dueAt = null), now))
    }

    @Test
    fun onlyPlainJotsAreMovedBySnoozing() {
        val plain = jot("2026-12-24T12:00")
        assertFalse(JotScheduleMath.snoozeKeepsDue(plain))
        assertTrue(JotScheduleMath.snoozeKeepsDue(plain.copy(repeat = JotRepeat())))
        assertTrue(JotScheduleMath.snoozeKeepsDue(plain.copy(endAt = plain.dueAt!! + 1)))
        assertTrue(JotScheduleMath.snoozeKeepsDue(plain.copy(allDay = true)))
        assertTrue(JotScheduleMath.snoozeKeepsDue(plain.copy(remindBeforeMinutes = 5)))
    }

    @Test
    fun overdueStartsWhenItEnds() {
        val meeting = jot("2026-12-24T12:00").copy(endAt = at("2026-12-24T13:00"))
        assertFalse(meeting.isOverdue(at("2026-12-24T12:30"), toronto))
        assertTrue(meeting.isOverdue(at("2026-12-24T13:00"), toronto))
        val allDay = jot("2026-12-24T09:00").copy(allDay = true)
        assertFalse(allDay.isOverdue(at("2026-12-24T23:59"), toronto))
        assertTrue(allDay.isOverdue(at("2026-12-25T00:00"), toronto))
        assertFalse(JotTask(text = "No date").isOverdue(at("2026-12-24T12:00"), toronto))
    }

    // endregion

    // region Schedule edits and labels

    @Test
    fun clearingOrInvertingTheTimeNormalizes() {
        val task = jot("2026-12-24T12:00", JotRepeat()).copy(endAt = at("2026-12-24T11:00"), remindBeforeMinutes = -3)
        assertNull(task.normalizedSchedule().endAt)
        assertEquals(0, task.normalizedSchedule().remindBeforeMinutes)
        val cleared = task.copy(dueAt = null, note = "n").normalizedSchedule()
        assertNull(cleared.schedule)
        assertNull(cleared.repeat)
        assertEquals(JotAlertTier.Passive, cleared.alertTier)
        assertEquals("n", cleared.note)
    }

    @Test
    fun movingKeepsTheLengthButNotAnAllDayFlag() {
        val meeting = jot("2026-12-24T12:00").copy(endAt = at("2026-12-24T13:00"))
        assertEquals("2026-12-25T16:00", local(meeting.movedTo(at("2026-12-25T15:00")).endAt))
        val allDay = jot("2026-12-24T09:00").copy(allDay = true, endAt = at("2026-12-26T09:00"))
        assertEquals(false to null, allDay.movedTo(at("2026-12-25T15:00")).let { it.allDay to it.endAt })
    }

    @Test
    fun repeatLabels() {
        fun label(unit: JotRepeatUnit, every: Int = 1, vararg days: Int) =
            JotScheduleLabels.repeat(JotRepeat(unit, every, days.toList()))
        assertEquals("Daily", label(JotRepeatUnit.Day))
        assertEquals("Every 3 days", label(JotRepeatUnit.Day, 3))
        assertEquals("Weekly on Sat", label(JotRepeatUnit.Week, 1, 6))
        assertEquals("Mon, Wed", label(JotRepeatUnit.Week, 1, 3, 1))
        assertEquals("Weekdays", JotScheduleLabels.repeat(JotRepeat.EveryWeekday))
        assertEquals("Every 2 weeks on Mon", label(JotRepeatUnit.Week, 2, 1))
        assertEquals("Yearly", label(JotRepeatUnit.Year))
    }

    @Test
    fun leadLabels() {
        assertEquals(
            listOf("On time", "5 minutes early", "30 minutes early", "1 hour early", "1 day early"),
            JotScheduleLabels.LeadChoices.map { JotScheduleLabels.lead(it) },
        )
        assertEquals("On the day", JotScheduleLabels.lead(0, allDay = true))
    }

    @Test
    fun whenAndRelativeLabelsForDurations() {
        val now = at("2026-12-24T12:30")
        val meeting = JotSchedule(at("2026-12-24T12:00"), endAt = at("2026-12-24T13:00"))
        assertTrue(JotScheduleLabels.whenLabel(meeting, now, true, toronto).endsWith("12:00 to 13:00"))
        assertTrue(JotScheduleLabels.relative(meeting, now, toronto).startsWith("Ends in"))
        val trip = JotSchedule(at("2026-12-23T09:00"), endAt = at("2026-12-25T09:00"), allDay = true)
        assertTrue(JotScheduleLabels.whenLabel(trip, now, true, toronto).endsWith("All day"))
        assertEquals("Today", JotScheduleLabels.relative(trip, now, toronto))
        assertEquals("Overdue 2d", JotScheduleLabels.relative(trip, at("2026-12-27T08:00"), toronto))
    }

    // endregion

    // region Draft

    private val now = at("2026-12-24T10:20")
    private fun draft(schedule: JotSchedule? = null) = JotScheduleDraft.from(schedule, now, toronto)

    @Test
    fun aNewDraftStartsAtTheNextFullHour() {
        assertEquals("2026-12-24T11:00", draft().start.toString())
        assertNull(draft().toSchedule(toronto).endAt)
    }

    @Test
    fun presetsMoveTheDay() {
        val base = draft().withStartTime(LocalTime.of(15, 0))
        fun start(preset: JotDatePreset) = base.withPreset(preset, now).start.toString()
        assertEquals("2026-12-24T15:00", start(JotDatePreset.Today))
        assertEquals("2026-12-25T15:00", start(JotDatePreset.Tomorrow))
        assertEquals("2026-12-31T15:00", start(JotDatePreset.NextWeek))
        assertEquals("2026-12-24T21:00", start(JotDatePreset.Tonight))
        // "Today" at a time that is already over is the next full hour instead.
        assertEquals(
            "2026-12-24T11:00",
            base.withStartTime(LocalTime.of(8, 0)).withPreset(JotDatePreset.Today, now).start.toString(),
        )
    }

    @Test
    fun theEndNeverPrecedesTheStart() {
        val base = draft().copy(duration = true).withStart(LocalDateTime.parse("2026-12-24T22:00"))
        assertEquals("2026-12-24T23:00", base.end.toString())
        assertEquals("2026-12-25T02:00", base.withEndTime(LocalTime.of(2, 0)).end.toString())
        val pulled = base.withEndDate(LocalDate.parse("2026-12-20"))
        assertEquals("2026-12-20T22:00" to "2026-12-20T23:00", pulled.start.toString() to pulled.end.toString())
        assertEquals("2026-12-28T23:00", base.withEndDate(LocalDate.parse("2026-12-28")).end.toString())
    }

    @Test
    fun allDayRoundTrips() {
        val picked = draft().copy(duration = true, allDay = true, remindBeforeMinutes = 30)
            .withStartDate(LocalDate.parse("2026-12-28")).withEndDate(LocalDate.parse("2026-12-30"))
        val schedule = picked.toSchedule(toronto)
        assertEquals("2026-12-28T09:00", local(schedule.dueAt))
        assertEquals("2026-12-30T09:00", local(schedule.endAt))
        // Half an hour before nine in the morning is not a reminder anyone picked.
        assertEquals(0, schedule.remindBeforeMinutes)
        assertEquals(schedule, draft(schedule).toSchedule(toronto))
    }

    @Test
    fun anotherZoneKeepsTheWallClockAndRemembersTheCity() {
        val schedule = draft().copy(zone = tokyo, city = "Tokyo")
            .withStart(LocalDateTime.parse("2026-12-26T14:00")).toSchedule(toronto)
        assertEquals("2026-12-26T14:00", local(schedule.dueAt, tokyo))
        assertEquals("2026-12-26T00:00", local(schedule.dueAt))
        assertEquals("Tokyo" to "Asia/Tokyo", schedule.sourceCity to schedule.sourceZoneId)
        assertEquals("2026-12-26T14:00", draft(schedule).start.toString())
        assertNull(draft(schedule).copy(zone = toronto).toSchedule(toronto).sourceZoneId)
    }

    @Test
    fun aRuleMovesTheStartToADayItAllows() {
        // The 26th is a Saturday.
        val saturday = draft().withStartDate(LocalDate.parse("2026-12-26"))
        assertEquals("2026-12-28", saturday.withRepeat(JotRepeat.EveryWeekday).start.toLocalDate().toString())
        assertEquals("2026-12-26", saturday.withRepeat(JotRepeat(JotRepeatUnit.Day)).start.toLocalDate().toString())
    }

    @Test
    fun zonesAreFoundByCityOffsetAndNickname() {
        assertEquals("GMT+5:30", JotZones.offset(ZoneId.of("Asia/Kolkata"), now))
        assertEquals("GMT-5", JotZones.offset(toronto, now))
        assertEquals("GMT", JotZones.offset(ZoneId.of("UTC"), now))
        assertTrue(JotZones.search("kolk", now).any { it.zoneId == "Asia/Kolkata" })
        assertEquals("America/New_York", JotZones.search("nyc", now).first().zoneId)
        assertTrue(JotZones.search("+5:30", now).all { JotZones.offset(ZoneId.of(it.zoneId), now) == "GMT+5:30" })
        assertTrue(JotZones.search("", now).size > 100)
        assertTrue(JotZones.search("qqqq", now).isEmpty())
    }

    // endregion
}
