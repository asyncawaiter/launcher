package de.mm20.launcher2.ui.launcher.search.jots

import de.mm20.launcher2.ui.launcher.jot.JotAlertTier
import de.mm20.launcher2.ui.launcher.jot.JotBucket
import de.mm20.launcher2.ui.launcher.jot.JotTimeParser
import de.mm20.launcher2.ui.launcher.search.rank.Certainty
import java.time.Instant
import java.time.ZoneId

/**
 * A jot the current query would save, shown as a "Save as Jot" row before anything is written.
 */
data class JotCapture(
    val text: String,
    val dueAt: Long?,
    val bucket: JotBucket,
    val tier: JotAlertTier,
    val certainty: Certainty,
) {
    /** "Today 8:00 PM · Alarm", or null for a jot without a time. */
    fun timeLabel(
        nowMillis: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
        twentyFourHours: Boolean = false,
    ): String? {
        val due = dueAt ?: return null
        val time = JotTimeParser.formatShortTime(due, nowMillis, zone, twentyFourHours)
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val dueDate = Instant.ofEpochMilli(due).atZone(zone).toLocalDate()
        val day = if (dueDate == today) "Today $time" else time
        return when (tier) {
            JotAlertTier.Alarm -> "$day · Alarm"
            JotAlertTier.Nudge -> "$day · Reminder"
            JotAlertTier.Passive -> day
        }
    }
}

object JotCaptureParser {

    private val prefixes = listOf("j ", "jot ", "+ ")

    /** Words that only hint at a time. On their own they are too common to imply a jot. */
    private val vagueTimeOnly = Regex("""(?i)\b(?:morning|wake\s*up|first\s+thing)\b""")
    private val tomorrow = Regex("""(?i)\b(?:tomorrow|tmrw|tmr)\b""")

    /**
     * Reads [query] as a jot to save:
     * - `j <text>`, `jot <text>` or `+ <text>` always is one;
     * - any other query is one only if it holds both a real time ("in 2h", "8am !!", "tonight",
     *   "tomorrow 9am") and something to be reminded of.
     */
    fun parse(
        query: String,
        nowMillis: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): JotCapture? {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return null

        val explicit = trimmed.startsWith("!")
        val body = if (explicit) trimmed.drop(1).trimStart() else trimmed
        val prefix = prefixes.firstOrNull { body.startsWith(it, ignoreCase = true) }

        if (prefix != null) {
            val payload = body.substring(prefix.length).trim()
            if (payload.isEmpty()) return null
            val parsed = JotTimeParser.parse(payload, nowMillis, zone)
            return JotCapture(
                text = parsed.cleanText,
                dueAt = parsed.dueAt,
                bucket = parsed.suggestedBucket,
                tier = parsed.suggestedTier,
                certainty = if (explicit) Certainty.Explicit else Certainty.Bare,
            )
        }
        if (explicit) return null

        val parsed = JotTimeParser.parse(trimmed, nowMillis, zone)
        val due = parsed.dueAt ?: return null
        // The parser falls back to the whole input when nothing but the time was typed.
        if (parsed.cleanText.isBlank() || parsed.cleanText == trimmed) return null
        if (vagueTimeOnly.containsMatchIn(trimmed) && !tomorrow.containsMatchIn(trimmed) &&
            parsed.matchedLabel?.startsWith("Morning") == true
        ) {
            return null
        }
        return JotCapture(
            text = parsed.cleanText,
            dueAt = due,
            bucket = parsed.suggestedBucket,
            tier = parsed.suggestedTier,
            certainty = Certainty.Implied,
        )
    }
}
