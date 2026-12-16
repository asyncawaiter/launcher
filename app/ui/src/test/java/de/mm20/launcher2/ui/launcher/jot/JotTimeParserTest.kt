package de.mm20.launcher2.ui.launcher.jot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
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
}
