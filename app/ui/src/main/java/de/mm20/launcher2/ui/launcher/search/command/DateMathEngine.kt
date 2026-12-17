package de.mm20.launcher2.ui.launcher.search.command

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Period
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.abs

/**
 * The answer to a question about dates.
 *
 * @param headline the answer itself: a date, a number of days, or a weekday.
 * @param caption what the answer is to.
 * @param detail the same span said another way, when that helps.
 */
data class DateMathResult(
    val headline: String,
    val caption: String,
    val detail: String?,
    val copyText: String,
)

/**
 * Answers date questions typed into Search:
 * - `90 days from now`, `in 3 weeks`, `2 weeks ago`, `30 days after Jan 1`
 * - `days until Dec 25`, `weeks since Jan 1`, `days between Mar 1 and Apr 15`
 * - `what day is Jul 4 2026`
 *
 * A query that merely starts like one of these but names no date is left alone.
 */
object DateMathEngine {

    private enum class Span(val chrono: ChronoUnit, val singular: String) {
        Days(ChronoUnit.DAYS, "day"),
        Weeks(ChronoUnit.WEEKS, "week"),
        Months(ChronoUnit.MONTHS, "month"),
        Years(ChronoUnit.YEARS, "year"),
    }

    /** Which year a date written without one belongs to. */
    private enum class Lean { Future, Past, ThisYear }

    private const val UnitPattern = """days?|weeks?|wks?|months?|mos?|years?|yrs?"""
    private const val CountPattern = """\d{1,5}|an?|one"""
    private val ignoreCase = setOf(RegexOption.IGNORE_CASE)

    private val fromToday = Regex(
        """^(?:in\s+)?($CountPattern)\s*($UnitPattern)\s+(?:from\s+(?:now|today)|later|hence|ahead)$""", ignoreCase,
    )
    private val inSpan = Regex("""^in\s+($CountPattern)\s*($UnitPattern)$""", ignoreCase)
    private val ago = Regex(
        """^($CountPattern)\s*($UnitPattern)\s+(?:ago|back|before\s+(?:now|today))$""", ignoreCase,
    )
    private val relative = Regex(
        """^($CountPattern)\s*($UnitPattern)\s+(after|from|since|before)\s+(.+)$""", ignoreCase,
    )
    private val between = Regex(
        """^(?:how\s+many\s+)?($UnitPattern)\s+between\s+(.+?)\s+(?:and|to)\s+(.+)$""", ignoreCase,
    )
    private val until = Regex(
        """^(?:how\s+many\s+)?($UnitPattern)\s+(?:left\s+)?(?:until|till|til|to|before)\s+(.+)$""", ignoreCase,
    )
    private val untilBare = Regex("""^(?:how\s+long\s+)?(?:until|till|til)\s+(.+)$""", ignoreCase)
    private val since = Regex(
        """^(?:how\s+many\s+)?($UnitPattern)\s+(?:since|after|from)\s+(.+)$""", ignoreCase,
    )
    private val sinceBare = Regex("""^(?:how\s+long\s+)?since\s+(.+)$""", ignoreCase)
    private val weekday = Regex(
        """^(?:(?:what|which)\s+day\s+(?:of\s+the\s+week\s+)?(?:is|was|will)(?:\s+be)?|day\s+of\s+(?:the\s+)?week(?:\s+(?:is|was|for|on))?|weekday(?:\s+(?:of|for|on))?)\s+(.+)$""",
        ignoreCase,
    )

    private val isoDate = Regex("""^(\d{4})-(\d{1,2})-(\d{1,2})$""")
    private val monthFirst = Regex("""^([a-z]{3,9})\.?\s+(\d{1,2})(?:st|nd|rd|th)?(?:,?\s+(\d{4}))?$""", ignoreCase)
    private val dayFirst = Regex("""^(\d{1,2})(?:st|nd|rd|th)?\s+(?:of\s+)?([a-z]{3,9})\.?(?:,?\s+(\d{4}))?$""", ignoreCase)
    private val namedWeekday = Regex("""^(next|last|this)?\s*([a-z]{3,9})$""", ignoreCase)

    private val months = listOf(
        "january", "february", "march", "april", "may", "june",
        "july", "august", "september", "october", "november", "december",
    )
    private val holidays = mapOf(
        "christmas" to (12 to 25),
        "xmas" to (12 to 25),
        "christmas eve" to (12 to 24),
        "new year" to (1 to 1),
        "new years" to (1 to 1),
        "new year's" to (1 to 1),
        "new years day" to (1 to 1),
        "new year's day" to (1 to 1),
        "new years eve" to (12 to 31),
        "new year's eve" to (12 to 31),
        "halloween" to (10 to 31),
        "valentines day" to (2 to 14),
        "valentine's day" to (2 to 14),
    )

    private val dateFormat = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.US)

    fun parse(rawQuery: String, today: LocalDate = LocalDate.now()): DateMathResult? {
        val query = rawQuery.trim().trimEnd('?').trim()
        if (query.length < 5) return null

        fromToday.matchEntire(query)?.let { m ->
            return shifted(today, count(m.groupValues[1]), unit(m.groupValues[2]), forward = true, from = null)
        }
        inSpan.matchEntire(query)?.let { m ->
            return shifted(today, count(m.groupValues[1]), unit(m.groupValues[2]), forward = true, from = null)
        }
        ago.matchEntire(query)?.let { m ->
            return shifted(today, count(m.groupValues[1]), unit(m.groupValues[2]), forward = false, from = null)
        }
        relative.matchEntire(query)?.let { m ->
            val forward = !m.groupValues[3].equals("before", ignoreCase = true)
            val anchor = date(m.groupValues[4], today, Lean.ThisYear) ?: return@let
            return shifted(anchor, count(m.groupValues[1]), unit(m.groupValues[2]), forward, from = anchor)
        }
        between.matchEntire(query)?.let { m ->
            val start = date(m.groupValues[2], today, Lean.ThisYear) ?: return@let
            val end = date(m.groupValues[3], today, Lean.ThisYear) ?: return@let
            return span(start, end, unit(m.groupValues[1]), caption = "${start.format(dateFormat)} → ${end.format(dateFormat)}")
        }
        until.matchEntire(query)?.let { m ->
            val target = date(m.groupValues[2], today, Lean.Future) ?: return@let
            return distance(today, target, unit(m.groupValues[1]))
        }
        untilBare.matchEntire(query)?.let { m ->
            val target = date(m.groupValues[1], today, Lean.Future) ?: return@let
            return distance(today, target, Span.Days)
        }
        since.matchEntire(query)?.let { m ->
            val target = date(m.groupValues[2], today, Lean.Past) ?: return@let
            return distance(today, target, unit(m.groupValues[1]))
        }
        sinceBare.matchEntire(query)?.let { m ->
            val target = date(m.groupValues[1], today, Lean.Past) ?: return@let
            return distance(today, target, Span.Days)
        }
        weekday.matchEntire(query)?.let { m ->
            val target = date(m.groupValues[1], today, Lean.ThisYear) ?: return@let
            val name = target.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.US)
            val formatted = target.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US))
            return DateMathResult(
                headline = name,
                caption = formatted,
                detail = away(today, target),
                copyText = "$name, $formatted",
            )
        }
        return null
    }

    /** [anchor] moved by [count] units. [from] is null when the anchor is today. */
    private fun shifted(anchor: LocalDate, count: Long, unit: Span, forward: Boolean, from: LocalDate?): DateMathResult? {
        if (count <= 0) return null
        val target = try {
            anchor.plus(if (forward) count else -count, unit.chrono)
        } catch (_: RuntimeException) {
            return null
        }
        val span = plural(count, unit)
        val caption = when {
            from != null -> "$span ${if (forward) "after" else "before"} ${from.format(dateFormat)}"
            forward -> "$span from today"
            else -> "$span ago"
        }
        val days = abs(ChronoUnit.DAYS.between(anchor, target))
        val formatted = target.format(dateFormat)
        return DateMathResult(
            headline = formatted,
            caption = caption,
            detail = if (unit == Span.Days) weeksAndDays(days) else plural(days, Span.Days),
            copyText = formatted,
        )
    }

    /** How far [target] is from [today], counted in [unit]. */
    private fun distance(today: LocalDate, target: LocalDate, unit: Span): DateMathResult {
        val formatted = target.format(dateFormat)
        if (target == today) {
            return DateMathResult(headline = "Today", caption = formatted, detail = null, copyText = "Today")
        }
        val caption = if (target.isAfter(today)) "until $formatted" else "since $formatted"
        return span(minOf(today, target), maxOf(today, target), unit, caption)
    }

    private fun span(start: LocalDate, end: LocalDate, unit: Span, caption: String): DateMathResult {
        val (from, to) = if (end.isBefore(start)) end to start else start to end
        val days = ChronoUnit.DAYS.between(from, to)
        val headline = when (unit) {
            Span.Days -> plural(days, Span.Days)
            Span.Weeks -> weeksAndDays(days) ?: plural(days, Span.Days)
            Span.Months, Span.Years -> period(Period.between(from, to))
        }
        val detail = when (unit) {
            Span.Days -> weeksAndDays(days)
            else -> plural(days, Span.Days)
        }
        return DateMathResult(headline = headline, caption = caption, detail = detail, copyText = headline)
    }

    private fun away(today: LocalDate, target: LocalDate): String {
        val days = ChronoUnit.DAYS.between(today, target)
        return when {
            days == 0L -> "Today"
            days > 0 -> "in ${plural(days, Span.Days)}"
            else -> "${plural(-days, Span.Days)} ago"
        }
    }

    /** "12 weeks, 6 days", or null for less than a week. */
    private fun weeksAndDays(days: Long): String? {
        if (days < 7) return null
        val weeks = plural(days / 7, Span.Weeks)
        val rest = days % 7
        return if (rest == 0L) weeks else "$weeks, ${plural(rest, Span.Days)}"
    }

    private fun period(period: Period): String {
        val parts = buildList {
            if (period.years > 0) add(plural(period.years.toLong(), Span.Years))
            if (period.months > 0) add(plural(period.months.toLong(), Span.Months))
            if (period.days > 0 || isEmpty()) add(plural(period.days.toLong(), Span.Days))
        }
        return parts.joinToString(", ")
    }

    private fun plural(count: Long, unit: Span): String =
        if (count == 1L) "1 ${unit.singular}" else "$count ${unit.singular}s"

    private fun count(text: String): Long = text.toLongOrNull() ?: 1L

    private fun unit(text: String): Span = when (text.lowercase().first()) {
        'd' -> Span.Days
        'w' -> Span.Weeks
        'm' -> Span.Months
        else -> Span.Years
    }

    private fun date(text: String, today: LocalDate, lean: Lean): LocalDate? {
        val clean = text.trim().lowercase().removePrefix("the ").trim()
        when (clean) {
            "today", "now" -> return today
            "tomorrow" -> return today.plusDays(1)
            "yesterday" -> return today.minusDays(1)
        }
        holidays[clean]?.let { (month, day) -> return resolve(null, month, day, today, lean) }

        isoDate.matchEntire(clean)?.let { m ->
            return resolve(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt(), today, lean)
        }
        monthFirst.matchEntire(clean)?.let { m ->
            val month = month(m.groupValues[1]) ?: return@let
            return resolve(m.groupValues[3].toIntOrNull(), month, m.groupValues[2].toInt(), today, lean)
        }
        dayFirst.matchEntire(clean)?.let { m ->
            val month = month(m.groupValues[2]) ?: return@let
            return resolve(m.groupValues[3].toIntOrNull(), month, m.groupValues[1].toInt(), today, lean)
        }
        namedWeekday.matchEntire(clean)?.let { m ->
            val day = dayOfWeek(m.groupValues[2]) ?: return@let
            val past = m.groupValues[1] == "last" || (m.groupValues[1].isEmpty() && lean == Lean.Past)
            return if (past) today.with(TemporalAdjusters.previous(day)) else today.with(TemporalAdjusters.next(day))
        }
        return null
    }

    private fun resolve(year: Int?, month: Int, day: Int, today: LocalDate, lean: Lean): LocalDate? {
        fun of(y: Int): LocalDate? = try {
            LocalDate.of(y, month, day)
        } catch (_: RuntimeException) {
            null
        }
        if (year != null) return of(year)
        val thisYear = of(today.year) ?: return null
        return when (lean) {
            Lean.ThisYear -> thisYear
            Lean.Future -> if (thisYear.isBefore(today)) of(today.year + 1) else thisYear
            Lean.Past -> if (thisYear.isAfter(today)) of(today.year - 1) else thisYear
        }
    }

    /** A month by its name or any unambiguous start of it, three letters or more. */
    private fun month(name: String): Int? {
        val lower = name.lowercase()
        if (lower == "sept") return 9
        val index = months.indexOfFirst { it.startsWith(lower) }
        return if (index >= 0) index + 1 else null
    }

    private fun dayOfWeek(name: String): DayOfWeek? {
        val lower = name.lowercase()
        return DayOfWeek.entries.firstOrNull { it.name.lowercase().startsWith(lower) && lower.length >= 3 }
    }
}
