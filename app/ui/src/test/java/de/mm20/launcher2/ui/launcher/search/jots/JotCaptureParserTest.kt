package de.mm20.launcher2.ui.launcher.search.jots

import de.mm20.launcher2.ui.launcher.jot.JotAlertTier
import de.mm20.launcher2.ui.launcher.search.rank.Certainty
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class JotCaptureParserTest {

    private val zone = ZoneId.of("Asia/Kolkata")
    private val now = LocalDateTime.of(2026, 12, 17, 15, 0).atZone(zone).toInstant().toEpochMilli()

    private fun parse(query: String) = JotCaptureParser.parse(query, now, zone)

    @Test
    fun `prefixes always capture`() {
        assertEquals("buy milk", parse("j buy milk")?.text)
        assertEquals("buy milk", parse("+ buy milk")?.text)
        assertEquals("buy milk", parse("jot buy milk")?.text)
        assertEquals(Certainty.Bare, parse("j buy milk")?.certainty)
        assertEquals(Certainty.Explicit, parse("!j buy milk")?.certainty)
    }

    @Test
    fun `a prefix alone is not a jot`() {
        assertNull(parse("j "))
        assertNull(parse("+"))
        assertNull(parse("jira"))
    }

    @Test
    fun `a real time implies a jot`() {
        val capture = parse("call rohit in 2h")
        assertNotNull(capture)
        assertEquals("call rohit", capture!!.text)
        assertEquals(Certainty.Implied, capture.certainty)
        assertEquals(now + 2 * 60 * 60 * 1000L, capture.dueAt)
    }

    @Test
    fun `plain queries and bare times are not jots`() {
        assertNull(parse("google pay"))
        assertNull(parse("8am"))
        assertNull(parse("good morning"))
    }

    @Test
    fun `the chip shows day, time and tier`() {
        val alarm = parse("j stretch 8pm !!")!!
        assertEquals(JotAlertTier.Alarm, alarm.tier)
        assertEquals("Today 8:00 PM · Alarm", alarm.timeLabel(now, zone))

        val tomorrow = parse("j standup tomorrow 9am")!!
        assertEquals("Tmrw 9:00 AM · Reminder", tomorrow.timeLabel(now, zone))

        assertNull(parse("j buy milk")!!.timeLabel(now, zone))
    }
}
