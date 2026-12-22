package de.mm20.launcher2.ui.launcher.jot

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

data class ParsedJotInput(
    val cleanText: String,
    val dueAt: Long? = null,
    val suggestedBucket: JotBucket = JotBucket.Now,
    val suggestedTier: JotAlertTier = JotAlertTier.Passive,
    val matchedLabel: String? = null,
)

object JotTimeParser {

    /** Active reminders due within today..today+7d (inclusive) appear on the home screen. */
    const val HOME_ROLLING_WINDOW_DAYS = 7L

    private val time12hFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
    private val time24hFmt = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
    private val weekdayFmt = DateTimeFormatter.ofPattern("EEE", Locale.getDefault())
    private val monthDayFmt = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
    private val monthDayYearFmt = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())
    private val weekdayMonthDayFmt = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())
    private val weekdayMonthDayYearFmt = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.getDefault())

    private val relativeRegex = Regex(
        """(?i)(?:\b(?:in|after)\s+|\+)(\d{1,3})\s*(?:(h|hr|hrs|hour|hours)\s*(?:(\d{1,2})\s*(?:m|min|mins|minute|minutes))?|(m|min|mins|minute|minutes))\b"""
    )

    private val relativeDayWeekRegex = Regex(
        """(?i)(?:\b(?:in|after)\s+|\+)(\d{1,3})\s*(d|day|days|w|wk|wks|week|weeks)\b"""
    )

    private val monthPattern =
        """jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:t|tember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?"""

    // Matches "Dec 25 9am", "on Jan 14, 2027 at 3:30pm" — requires an explicit clock time so plain
    // notes like "Spa booking 14th feb" stay untimed.
    private val monthDayWithTimeRegex = Regex(
        """(?i)\b(?:on\s+)?($monthPattern)\s+(\d{1,2})(?:st|nd|rd|th)?(?:,?\s+(\d{4}))?(?:\s+at)?\s+(\d{1,2})(?::(\d{2}))?\s*(am|pm)\b"""
    )

    // Matches "25 Dec 9am", "14th Jan 2027 at 3:30pm".
    private val dayMonthWithTimeRegex = Regex(
        """(?i)\b(?:on\s+)?(\d{1,2})(?:st|nd|rd|th)?\s+($monthPattern)(?:,?\s+(\d{4}))?(?:\s+at)?\s+(\d{1,2})(?::(\d{2}))?\s*(am|pm)\b"""
    )

    private val tomorrowTimeRegex = Regex(
        """(?i)\b(?:tomorrow|tmrw|tmr)\s+(?:at\s+)?(\d{1,2})(?::(\d{2}))?\s*(am|pm)?\b"""
    )

    private val tonightTimeRegex = Regex(
        """(?i)\btonight\s+(?:at\s+)?(\d{1,2})(?::(\d{2}))?\s*(am|pm)?\b"""
    )

    private val explicitClockRegex = Regex(
        """(?i)(?:\bat\s+)?(\d{1,2})(?::(\d{2}))?\s*(am|pm)\b|\bat\s+(\d{1,2}):(\d{2})\b"""
    )

    private val tomorrowMorningRegex = Regex(
        """(?i)\b(?:tomorrow\s+morning|tmrw\s+morning|when\s+i\s+wake(?:\s+up)?|after\s+i\s+wake(?:\s+up)?|wake\s*up|first\s+thing|morning)\b"""
    )

    private val tonightWordRegex = Regex("""(?i)\btonight\b""")

    private val alarmKeywordRegex = Regex("""(?i)(?:\balarm\b|!!)""")
    private val nudgeKeywordRegex = Regex("""(?i)\bremind(?:er)?\b""")

    fun parse(rawInput: String, nowMillis: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): ParsedJotInput {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return ParsedJotInput(cleanText = "")
        }

        val nowZdt = Instant.ofEpochMilli(nowMillis).atZone(zone)
        var working = trimmed
        var dueAt: Long? = null
        var bucket = JotBucket.Now
        var matchedLabel: String? = null

        val explicitAlarm = alarmKeywordRegex.containsMatchIn(working)
        val explicitNudge = nudgeKeywordRegex.containsMatchIn(working)

        // 1. Relative duration: "in 2h", "in 1h 30m", "+45m"
        val relMatch = relativeRegex.find(working)
        if (relMatch != null) {
            val firstNum = relMatch.groupValues[1].toLongOrNull() ?: 0L
            val hourUnit = relMatch.groupValues[2]
            val extraMins = relMatch.groupValues[3].toLongOrNull() ?: 0L
            val totalMins = if (hourUnit.isNotEmpty()) {
                firstNum * 60L + extraMins
            } else {
                firstNum
            }
            if (totalMins > 0L) {
                dueAt = nowMillis + totalMins * 60_000L
                bucket = if (totalMins <= 90L) JotBucket.Now else JotBucket.Today
                matchedLabel = formatShortTime(dueAt, nowMillis, zone)
                working = removeSpan(working, relMatch.range)
            }
        }

        // 1b. Relative days/weeks: "in 3 days", "+2w"
        if (dueAt == null) {
            val dayWeekMatch = relativeDayWeekRegex.find(working)
            if (dayWeekMatch != null) {
                val count = dayWeekMatch.groupValues[1].toLongOrNull() ?: 0L
                val unit = dayWeekMatch.groupValues[2].lowercase()
                val days = if (unit.startsWith("w")) count * 7L else count
                if (days > 0L) {
                    val target = nowZdt.plusDays(days)
                    dueAt = target.toInstant().toEpochMilli()
                    bucket = JotBucket.Today
                    matchedLabel = formatShortTime(dueAt, nowMillis, zone)
                    working = removeSpan(working, dayWeekMatch.range)
                }
            }
        }

        // 1c. Explicit calendar date + clock time: "Dec 25 9am", "14th Jan 2027 at 3:30pm"
        if (dueAt == null) {
            val mdMatch = monthDayWithTimeRegex.find(working)
            val dmMatch = if (mdMatch == null) dayMonthWithTimeRegex.find(working) else null
            val match = mdMatch ?: dmMatch
            if (match != null) {
                val monthStr = if (mdMatch != null) match.groupValues[1] else match.groupValues[2]
                val dayRaw = (if (mdMatch != null) match.groupValues[2] else match.groupValues[1]).toIntOrNull()
                val yearRaw = match.groupValues[3].toIntOrNull()
                val parsedTime = resolveClockTime(
                    hourRaw = match.groupValues[4].toIntOrNull(),
                    minRaw = match.groupValues[5].toIntOrNull() ?: 0,
                    ampm = match.groupValues[6].lowercase(),
                    defaultAmPmIfAmbiguous = null,
                )
                val resolvedDate = resolveCalendarDate(monthStr, dayRaw, yearRaw, nowZdt, parsedTime)
                if (parsedTime != null && resolvedDate != null) {
                    val target = resolvedDate.atTime(parsedTime).atZone(zone)
                    dueAt = target.toInstant().toEpochMilli()
                    bucket = JotBucket.Today
                    matchedLabel = formatShortTime(dueAt, nowMillis, zone)
                    working = removeSpan(working, match.range)
                }
            }
        }

        // 2. Tomorrow at HH[:MM][am|pm]
        if (dueAt == null) {
            val tmrwMatch = tomorrowTimeRegex.find(working)
            if (tmrwMatch != null) {
                val parsed = resolveClockTime(
                    hourRaw = tmrwMatch.groupValues[1].toIntOrNull(),
                    minRaw = tmrwMatch.groupValues[2].toIntOrNull() ?: 0,
                    ampm = tmrwMatch.groupValues[3].lowercase().ifEmpty { null },
                    defaultAmPmIfAmbiguous = "am",
                )
                if (parsed != null) {
                    val target = nowZdt.toLocalDate().plusDays(1).atTime(parsed).atZone(zone)
                    dueAt = target.toInstant().toEpochMilli()
                    bucket = if (parsed.hour < 12) JotBucket.Morning else JotBucket.Today
                    matchedLabel = "Tmrw ${parsed.format(time12hFmt)}"
                    working = removeSpan(working, tmrwMatch.range)
                }
            }
        }

        // 3. Tonight at HH[:MM][am|pm]
        if (dueAt == null) {
            val tonightMatch = tonightTimeRegex.find(working)
            if (tonightMatch != null) {
                val parsed = resolveClockTime(
                    hourRaw = tonightMatch.groupValues[1].toIntOrNull(),
                    minRaw = tonightMatch.groupValues[2].toIntOrNull() ?: 0,
                    ampm = tonightMatch.groupValues[3].lowercase().ifEmpty { "pm" },
                    defaultAmPmIfAmbiguous = "pm",
                )
                if (parsed != null) {
                    var target = nowZdt.toLocalDate().atTime(parsed).atZone(zone)
                    if (!target.isAfter(nowZdt)) target = target.plusDays(1)
                    dueAt = target.toInstant().toEpochMilli()
                    bucket = JotBucket.Today
                    matchedLabel = "Tonight ${parsed.format(time12hFmt)}"
                    working = removeSpan(working, tonightMatch.range)
                }
            }
        }

        // 4. Explicit clock time: "at 9pm", "8:30am", "at 14:30"
        if (dueAt == null) {
            val clockMatch = explicitClockRegex.find(working)
            if (clockMatch != null) {
                val is24h = clockMatch.groupValues[4].isNotEmpty()
                val parsed = if (is24h) {
                    resolveClockTime(
                        hourRaw = clockMatch.groupValues[4].toIntOrNull(),
                        minRaw = clockMatch.groupValues[5].toIntOrNull() ?: 0,
                        ampm = null,
                        defaultAmPmIfAmbiguous = null,
                    )
                } else {
                    resolveClockTime(
                        hourRaw = clockMatch.groupValues[1].toIntOrNull(),
                        minRaw = clockMatch.groupValues[2].toIntOrNull() ?: 0,
                        ampm = clockMatch.groupValues[3].lowercase(),
                        defaultAmPmIfAmbiguous = null,
                    )
                }
                if (parsed != null) {
                    var target = nowZdt.toLocalDate().atTime(parsed).atZone(zone)
                    if (!target.isAfter(nowZdt)) {
                        target = target.plusDays(1)
                    }
                    dueAt = target.toInstant().toEpochMilli()
                    bucket = if (target.toLocalDate().isAfter(nowZdt.toLocalDate()) && parsed.hour < 12) {
                        JotBucket.Morning
                    } else if ((dueAt - nowMillis) <= 90 * 60_000L) {
                        JotBucket.Now
                    } else {
                        JotBucket.Today
                    }
                    matchedLabel = formatShortTime(dueAt, nowMillis, zone)
                    working = removeSpan(working, clockMatch.range)
                }
            }
        }

        // 5. Keyword buckets ("tomorrow morning", "wake up", "first thing", "tonight")
        if (dueAt == null) {
            val morningMatch = tomorrowMorningRegex.find(working)
            if (morningMatch != null) {
                dueAt = nextMorningMillis(nowMillis, zone)
                bucket = JotBucket.Morning
                matchedLabel = "Morning 8:00 AM"
                working = removeSpan(working, morningMatch.range)
            } else {
                val tonightWord = tonightWordRegex.find(working)
                if (tonightWord != null) {
                    dueAt = tonightMillis(nowMillis, zone)
                    bucket = JotBucket.Today
                    matchedLabel = "Tonight 9:00 PM"
                    working = removeSpan(working, tonightWord.range)
                }
            }
        }

        // Clean up explicit alarm keyword only if something remains
        if (explicitAlarm) {
            val stripped = alarmKeywordRegex.replace(working, " ").replace(Regex("\\s+"), " ").trim()
            if (stripped.isNotBlank()) working = stripped
        }

        val finalText = working
            .replace(Regex("""\s{2,}"""), " ")
            .trim(' ', '-', ':', ',')
            .ifBlank { trimmed }

        val suggestedTier = when {
            explicitAlarm -> JotAlertTier.Alarm
            dueAt != null && explicitNudge -> JotAlertTier.Nudge
            dueAt != null -> JotAlertTier.Nudge
            else -> JotAlertTier.Passive
        }

        return ParsedJotInput(
            cleanText = finalText,
            dueAt = dueAt,
            suggestedBucket = bucket,
            suggestedTier = suggestedTier,
            matchedLabel = matchedLabel,
        )
    }

    private fun resolveClockTime(
        hourRaw: Int?,
        minRaw: Int,
        ampm: String?,
        defaultAmPmIfAmbiguous: String?,
    ): LocalTime? {
        if (hourRaw == null || minRaw !in 0..59) return null
        val effectiveAmPm = ampm ?: defaultAmPmIfAmbiguous
        val hour24 = when (effectiveAmPm) {
            "am" -> when (hourRaw) {
                in 1..11 -> hourRaw
                12 -> 0
                else -> return null
            }
            "pm" -> when (hourRaw) {
                in 1..11 -> hourRaw + 12
                12 -> 12
                else -> return null
            }
            else -> if (hourRaw in 0..23) hourRaw else return null
        }
        return LocalTime.of(hour24, minRaw)
    }

    private fun resolveCalendarDate(
        monthRaw: String,
        dayRaw: Int?,
        yearRaw: Int?,
        nowZdt: ZonedDateTime,
        time: LocalTime?,
    ): LocalDate? {
        if (dayRaw == null || dayRaw !in 1..31 || time == null) return null
        val month = when (monthRaw.lowercase().take(3)) {
            "jan" -> Month.JANUARY
            "feb" -> Month.FEBRUARY
            "mar" -> Month.MARCH
            "apr" -> Month.APRIL
            "may" -> Month.MAY
            "jun" -> Month.JUNE
            "jul" -> Month.JULY
            "aug" -> Month.AUGUST
            "sep" -> Month.SEPTEMBER
            "oct" -> Month.OCTOBER
            "nov" -> Month.NOVEMBER
            "dec" -> Month.DECEMBER
            else -> return null
        }
        val zone = nowZdt.zone
        if (yearRaw != null) {
            return runCatching { LocalDate.of(yearRaw, month, dayRaw) }.getOrNull()
        }
        val thisYear = runCatching { LocalDate.of(nowZdt.year, month, dayRaw) }.getOrNull()
        if (thisYear != null && thisYear.atTime(time).atZone(zone).isAfter(nowZdt)) {
            return thisYear
        }
        return runCatching { LocalDate.of(nowZdt.year + 1, month, dayRaw) }.getOrNull()
    }

    private fun removeSpan(text: String, range: IntRange): String {
        val before = text.substring(0, range.first)
        val after = text.substring((range.last + 1).coerceAtMost(text.length))
        return "$before $after".replace(Regex("\\s+"), " ").trim()
    }

    fun nextMorningMillis(nowMillis: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): Long {
        val nowZdt = Instant.ofEpochMilli(nowMillis).atZone(zone)
        val morningToday = nowZdt.toLocalDate().atTime(8, 0).atZone(zone)
        val target = if (morningToday.isAfter(nowZdt.plusMinutes(20))) {
            morningToday
        } else {
            nowZdt.toLocalDate().plusDays(1).atTime(8, 0).atZone(zone)
        }
        return target.toInstant().toEpochMilli()
    }

    fun tonightMillis(nowMillis: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): Long {
        val nowZdt = Instant.ofEpochMilli(nowMillis).atZone(zone)
        val tonight = nowZdt.toLocalDate().atTime(21, 0).atZone(zone)
        val target = if (tonight.isAfter(nowZdt.plusMinutes(15))) {
            tonight
        } else {
            nowZdt.toLocalDate().plusDays(1).atTime(21, 0).atZone(zone)
        }
        return target.toInstant().toEpochMilli()
    }

    fun customDateTimeMillis(
        date: LocalDate,
        hour24: Int,
        minute: Int,
        nowMillis: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): Long {
        val nowZdt = Instant.ofEpochMilli(nowMillis).atZone(zone)
        val today = nowZdt.toLocalDate()
        val safeDate = if (date.isBefore(today)) today else date
        var target = safeDate.atTime(hour24.coerceIn(0, 23), minute.coerceIn(0, 59)).atZone(zone)
        if (safeDate == today && !target.isAfter(nowZdt)) {
            target = target.plusDays(1)
        }
        return target.toInstant().toEpochMilli()
    }

    fun customTimeMillis(
        hour24: Int,
        minute: Int,
        tomorrow: Boolean,
        nowMillis: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): Long {
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val baseDate = if (tomorrow) today.plusDays(1) else today
        return customDateTimeMillis(baseDate, hour24, minute, nowMillis, zone)
    }

    /**
     * True when [dueAt] lies strictly past the 1-week rolling home-screen window (today through
     * today + 7 calendar days inclusive). Untimed tasks (`dueAt == null`) always return false.
     */
    fun isBeyondHomeRollingWindow(
        dueAt: Long?,
        nowMillis: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): Boolean {
        if (dueAt == null) return false
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val cutoffMillis = today.plusDays(HOME_ROLLING_WINDOW_DAYS + 1)
            .atStartOfDay(zone)
            .toInstant()
            .toEpochMilli()
        return dueAt >= cutoffMillis
    }

    /** Converts a local calendar date to Material3 DatePicker's UTC midnight epoch millis. */
    fun localDateToUtcPickerMillis(date: LocalDate): Long =
        date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    /** Converts Material3 DatePicker's UTC midnight epoch millis back to a [LocalDate]. */
    fun utcPickerMillisToLocalDate(utcMillis: Long): LocalDate =
        Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.UTC).toLocalDate()

    /** Human-readable full date label for the date+time picker banner (zero truncation). */
    fun formatPickerDateLabel(
        date: LocalDate,
        nowMillis: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        return when {
            date == today -> "Today · ${date.format(weekdayMonthDayFmt)}"
            date == today.plusDays(1) -> "Tomorrow · ${date.format(weekdayMonthDayFmt)}"
            date.year == today.year -> date.format(weekdayMonthDayFmt)
            else -> date.format(weekdayMonthDayYearFmt)
        }
    }

    fun formatShortTime(
        targetMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
        twentyFourHours: Boolean = false,
    ): String {
        val nowDate = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val targetZdt = Instant.ofEpochMilli(targetMillis).atZone(zone)
        val targetDate = targetZdt.toLocalDate()
        val timePart = targetZdt.format(if (twentyFourHours) time24hFmt else time12hFmt)
        return when {
            targetDate == nowDate -> timePart
            targetDate == nowDate.plusDays(1) -> "Tmrw $timePart"
            targetDate == nowDate.minusDays(1) -> "Yest $timePart"
            targetDate.isAfter(nowDate) && !targetDate.isAfter(nowDate.plusDays(6)) ->
                "${targetZdt.format(weekdayFmt)} $timePart"
            targetDate.year == nowDate.year ->
                "${targetZdt.format(monthDayFmt)}, $timePart"
            else ->
                "${targetZdt.format(monthDayYearFmt)}, $timePart"
        }
    }

    /**
     * Splits a due timestamp into `(dayLabel, clockLabel)` for the vertical timeline gutter so
     * neither part ever truncates (e.g. `"Today"` / `"1:45 p.m."`, `"Tmrw"` / `"2:30 a.m."`,
     * `"Thu"` / `"9:00 a.m."`).
     */
    fun formatTimelineParts(
        targetMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
        twentyFourHours: Boolean = false,
    ): Pair<String, String> {
        val nowDate = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val targetZdt = Instant.ofEpochMilli(targetMillis).atZone(zone)
        val targetDate = targetZdt.toLocalDate()
        val clockPart = targetZdt.format(if (twentyFourHours) time24hFmt else time12hFmt)
        val dayPart = when {
            targetDate == nowDate -> "Today"
            targetDate == nowDate.plusDays(1) -> "Tmrw"
            targetDate == nowDate.minusDays(1) -> "Yest"
            targetDate.isAfter(nowDate) && !targetDate.isAfter(nowDate.plusDays(6)) ->
                targetZdt.format(weekdayFmt)
            else -> targetZdt.format(monthDayFmt)
        }
        return dayPart to clockPart
    }

    fun formatLocalDueSummary(
        targetMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        twentyFourHours: Boolean = false,
        localZone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val localTime = formatShortTime(
            targetMillis = targetMillis,
            nowMillis = nowMillis,
            zone = localZone,
            twentyFourHours = twentyFourHours,
        )
        val relative = formatRelativeDue(targetMillis, nowMillis)
        return "$localTime · $relative"
    }

    fun formatDueSummary(
        targetMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        twentyFourHours: Boolean = false,
        sourceCity: String? = null,
        sourceZoneId: String? = null,
        localZone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val localTime = formatShortTime(
            targetMillis = targetMillis,
            nowMillis = nowMillis,
            zone = localZone,
            twentyFourHours = twentyFourHours,
        )
        val worldTag = JotWorldClockBridge.formatSourceZoneTag(
            dueAt = targetMillis,
            sourceCity = sourceCity,
            sourceZoneId = sourceZoneId,
            twentyFourHours = twentyFourHours,
            localZone = localZone,
        )
        val relative = formatRelativeDue(targetMillis, nowMillis)
        return if (worldTag != null) {
            "$localTime · $worldTag · $relative"
        } else {
            "$localTime · $relative"
        }
    }

    fun formatRelativeDue(targetMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val diffMin = (targetMillis - nowMillis) / 60_000L
        val absMin = abs(diffMin)
        val span = when {
            absMin < 1L -> "now"
            absMin < 60L -> "${absMin}m"
            absMin < 24L * 60L -> {
                val h = absMin / 60L
                val m = absMin % 60L
                if (m == 0L) "${h}h" else "${h}h ${m}m"
            }
            else -> "${absMin / (24L * 60L)}d"
        }
        return when {
            diffMin < -1L -> "Overdue $span"
            diffMin <= 1L -> "Due now"
            else -> "in $span"
        }
    }

    fun formatAge(createdAt: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val diffMin = ((nowMillis - createdAt) / 60_000L).coerceAtLeast(0L)
        return when {
            diffMin < 2L -> "just now"
            diffMin < 60L -> "${diffMin}m ago"
            diffMin < 24L * 60L -> "${diffMin / 60L}h ago"
            else -> "${diffMin / (24L * 60L)}d ago"
        }
    }
}
