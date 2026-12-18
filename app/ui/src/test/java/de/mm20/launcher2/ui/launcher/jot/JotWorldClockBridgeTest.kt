package de.mm20.launcher2.ui.launcher.jot

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class JotWorldClockBridgeTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun `formatSourceZoneTag shows target city time when timezone differs from local`() {
        val ist = ZoneId.of("Asia/Kolkata")
        val target = ZonedDateTime.of(2026, 12, 18, 18, 30, 0, 0, ist).toInstant().toEpochMilli()

        // 18:30 IST == 21:00 Singapore (UTC+8)
        val tag24 = JotWorldClockBridge.formatSourceZoneTag(
            dueAt = target,
            sourceCity = "Singapore",
            sourceZoneId = "Asia/Singapore",
            twentyFourHours = true,
            localZone = ist,
        )
        assertEquals("21:00 Singapore", tag24)

        val tag12 = JotWorldClockBridge.formatSourceZoneTag(
            dueAt = target,
            sourceCity = "Singapore",
            sourceZoneId = "Asia/Singapore",
            twentyFourHours = false,
            localZone = ist,
        )
        assertTrue(tag12 != null && tag12.contains("9:00") && tag12.endsWith("Singapore"))
    }

    @Test
    fun `formatSourceZoneTag returns null when source timezone matches local timezone`() {
        val ist = ZoneId.of("Asia/Kolkata")
        val target = ZonedDateTime.of(2026, 12, 18, 18, 30, 0, 0, ist).toInstant().toEpochMilli()

        val tag = JotWorldClockBridge.formatSourceZoneTag(
            dueAt = target,
            sourceCity = "Mumbai",
            sourceZoneId = "Asia/Kolkata",
            twentyFourHours = true,
            localZone = ist,
        )
        assertNull(tag)
    }

    @Test
    fun `formatSourceZoneTag returns null safely on invalid zone id`() {
        val target = 1_797_600_000_000L
        assertNull(
            JotWorldClockBridge.formatSourceZoneTag(
                dueAt = target,
                sourceCity = "Atlantis",
                sourceZoneId = "Invalid/Zone",
                twentyFourHours = true,
            )
        )
    }

    @Test
    fun `formatDueSummary includes source city time and relative span`() {
        val ist = ZoneId.of("Asia/Kolkata")
        val now = ZonedDateTime.of(2026, 12, 18, 16, 30, 0, 0, ist).toInstant().toEpochMilli()
        val due = ZonedDateTime.of(2026, 12, 18, 18, 37, 0, 0, ist).toInstant().toEpochMilli()

        val summary = JotTimeParser.formatDueSummary(
            targetMillis = due,
            nowMillis = now,
            twentyFourHours = true,
            sourceCity = "Singapore",
            sourceZoneId = "Asia/Singapore",
            localZone = ist,
        )
        assertEquals("18:37 · 21:07 Singapore · in 2h 7m", summary)
    }

    @Test
    fun `JotTask json remains backwards compatible without source timezone fields`() {
        val legacyJson = """
            {"id":"legacy-1","text":"Call mom","createdAt":1700000000000,"bucket":"Now","pinned":false,"dueAt":1700003600000,"alertTier":"Alarm","completedAt":null,"snoozeCount":0}
        """.trimIndent()

        val decoded = json.decodeFromString<JotTask>(legacyJson)
        assertEquals("legacy-1", decoded.id)
        assertEquals("Call mom", decoded.text)
        assertNull(decoded.sourceCity)
        assertNull(decoded.sourceZoneId)

        val enriched = decoded.copy(sourceCity = "London", sourceZoneId = "Europe/London")
        val roundTripped = json.decodeFromString<JotTask>(json.encodeToString(enriched))
        assertNotNull(roundTripped.sourceCity)
        assertEquals("London", roundTripped.sourceCity)
        assertEquals("Europe/London", roundTripped.sourceZoneId)
    }
}
