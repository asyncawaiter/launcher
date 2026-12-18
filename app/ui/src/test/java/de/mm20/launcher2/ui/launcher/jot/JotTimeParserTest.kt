package de.mm20.launcher2.ui.launcher.jot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class JotTimeParserTest {

    private val zone = ZoneId.of("Asia/Kolkata")
    // 2026-12-17 14:00 IST
    private val baseMillis = ZonedDateTime.of(2026, 12, 17, 14, 0, 0, 0, zone).toInstant().toEpochMilli()

    @Test
    fun parsesRelativeDuration() {
        val parsed = JotTimeParser.parse("Call Rohit in 2h", baseMillis, zone)
        assertEquals("Call Rohit", parsed.cleanText)
        assertEquals(baseMillis + 120 * 60_000L, parsed.dueAt)
        assertEquals(JotBucket.Today, parsed.suggestedBucket)
        assertEquals(JotAlertTier.Nudge, parsed.suggestedTier)
    }

    @Test
    fun parsesPlusMinutesAndAlarmKeyword() {
        val parsed = JotTimeParser.parse("Check oven +30m alarm", baseMillis, zone)
        assertEquals("Check oven", parsed.cleanText)
        assertEquals(baseMillis + 30 * 60_000L, parsed.dueAt)
        assertEquals(JotBucket.Now, parsed.suggestedBucket)
        assertEquals(JotAlertTier.Alarm, parsed.suggestedTier)
    }

    @Test
    fun parsesTomorrowClockTime() {
        val parsed = JotTimeParser.parse("Take meds tomorrow 8am !!", baseMillis, zone)
        val expected = ZonedDateTime.of(2026, 12, 18, 8, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals("Take meds", parsed.cleanText)
        assertEquals(expected, parsed.dueAt)
        assertEquals(JotBucket.Morning, parsed.suggestedBucket)
        assertEquals(JotAlertTier.Alarm, parsed.suggestedTier)
    }

    @Test
    fun parsesWakeUpBucket() {
        val parsed = JotTimeParser.parse("Review flight boarding pass wake up", baseMillis, zone)
        val expected = ZonedDateTime.of(2026, 12, 18, 8, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals("Review flight boarding pass", parsed.cleanText)
        assertEquals(expected, parsed.dueAt)
        assertEquals(JotBucket.Morning, parsed.suggestedBucket)
    }

    @Test
    fun leavesPlainJotPassive() {
        val parsed = JotTimeParser.parse("Buy USB-C cable", baseMillis, zone)
        assertEquals("Buy USB-C cable", parsed.cleanText)
        assertNull(parsed.dueAt)
        assertEquals(JotAlertTier.Passive, parsed.suggestedTier)
        assertNotNull(parsed.suggestedBucket)
    }

    @Test
    fun leavesBareDateNoteUntimed() {
        val parsed = JotTimeParser.parse("Spa booking 14th feb", baseMillis, zone)
        assertEquals("Spa booking 14th feb", parsed.cleanText)
        assertNull(parsed.dueAt)
        assertEquals(JotAlertTier.Passive, parsed.suggestedTier)
    }

    @Test
    fun parsesExplicitCalendarDateWithTime() {
        val parsed = JotTimeParser.parse("Renew passport 14th Jan 2027 at 10:30am alarm", baseMillis, zone)
        val expected = ZonedDateTime.of(2027, 1, 14, 10, 30, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals("Renew passport", parsed.cleanText)
        assertEquals(expected, parsed.dueAt)
        assertEquals(JotAlertTier.Alarm, parsed.suggestedTier)
    }

    @Test
    fun parsesRelativeDaysAndWeeks() {
        val parsed = JotTimeParser.parse("Follow up in 2 weeks", baseMillis, zone)
        val expected = ZonedDateTime.of(2026, 12, 31, 14, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals("Follow up", parsed.cleanText)
        assertEquals(expected, parsed.dueAt)
        assertEquals(JotAlertTier.Nudge, parsed.suggestedTier)
    }

    @Test
    fun customDateTimeMillisSupportsArbitraryFutureDatesAndUtcRoundTrip() {
        val targetDate = LocalDate.of(2027, 2, 14)
        val utcMillis = JotTimeParser.localDateToUtcPickerMillis(targetDate)
        assertEquals(targetDate, JotTimeParser.utcPickerMillisToLocalDate(utcMillis))

        val result = JotTimeParser.customDateTimeMillis(
            date = targetDate,
            hour24 = 9,
            minute = 15,
            nowMillis = baseMillis,
            zone = zone,
        )
        val expected = ZonedDateTime.of(2027, 2, 14, 9, 15, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(expected, result)
    }

    @Test
    fun formatShortTimeIncludesDateBeyondSixDaysAndYearWhenDifferent() {
        val inSevenDays = ZonedDateTime.of(2026, 12, 24, 9, 30, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(
            "Dec 24, 09:30",
            JotTimeParser.formatShortTime(inSevenDays, baseMillis, zone, twentyFourHours = true),
        )
        val nextYear = ZonedDateTime.of(2027, 1, 14, 15, 5, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(
            "Jan 14, 2027, 15:05",
            JotTimeParser.formatShortTime(nextYear, baseMillis, zone, twentyFourHours = true),
        )
    }

    @Test
    fun rollingWindowHidesDayPlusEightAndShowsDayPlusSeven() {
        val day7Late = ZonedDateTime.of(2026, 12, 24, 23, 59, 0, 0, zone).toInstant().toEpochMilli()
        val day8Start = ZonedDateTime.of(2026, 12, 25, 0, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertFalse(JotTimeParser.isBeyondHomeRollingWindow(day7Late, baseMillis, zone))
        assertTrue(JotTimeParser.isBeyondHomeRollingWindow(day8Start, baseMillis, zone))
        assertFalse(JotTimeParser.isBeyondHomeRollingWindow(null, baseMillis, zone))
    }
}
