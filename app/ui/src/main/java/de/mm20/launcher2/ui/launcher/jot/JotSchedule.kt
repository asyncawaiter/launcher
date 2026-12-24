package de.mm20.launcher2.ui.launcher.jot

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import java.nio.charset.StandardCharsets
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.UUID

@Serializable
enum class JotRepeatUnit { Day, Week, Month, Year }

@Serializable
data class JotRepeat(
    val unit: JotRepeatUnit = JotRepeatUnit.Day,
    val interval: Int = 1,
    /** ISO weekdays (Monday is 1), read for [JotRepeatUnit.Week] only. Empty means the due date's own. */
    val weekdays: List<Int> = emptyList(),
    /** The day a monthly or yearly jot returns to after a short month: Jan 31, Feb 28, Mar 31. */
    val monthDay: Int? = null,
) {
    companion object {
        const val MAX_INTERVAL = 999
        val EveryWeekday = JotRepeat(JotRepeatUnit.Week, weekdays = listOf(1, 2, 3, 4, 5))
    }
}

/** Everything about when a jot is due. Kept as one value so that it is edited and merged as one. */
@Immutable
data class JotSchedule(
    val dueAt: Long,
    /** Exclusive end of a duration. For [allDay] it is [JotScheduleMath.AllDayAlertTime] on the last day. */
    val endAt: Long? = null,
    /** [dueAt] is then [JotScheduleMath.AllDayAlertTime] on the day, which is when it alerts. */
    val allDay: Boolean = false,
    val remindBeforeMinutes: Int = 0,
    val repeat: JotRepeat? = null,
    val sourceCity: String? = null,
    val sourceZoneId: String? = null,
)

val JotTask.schedule: JotSchedule?
    get() = dueAt?.let {
        JotSchedule(it, endAt, allDay, remindBeforeMinutes, repeat, sourceCity, sourceZoneId)
    }

internal fun JotTask.withSchedule(next: JotSchedule?): JotTask = when (next) {
    null -> withoutSchedule()
    schedule -> this
    else -> copy(
        dueAt = next.dueAt,
        endAt = next.endAt,
        allDay = next.allDay,
        remindBeforeMinutes = next.remindBeforeMinutes,
        repeat = next.repeat,
        sourceCity = next.sourceCity,
        sourceZoneId = next.sourceZoneId,
        snoozedUntil = null,
    )
}

internal fun JotTask.withoutSchedule(): JotTask = copy(
    dueAt = null,
    alertTier = JotAlertTier.Passive,
    endAt = null,
    allDay = false,
    remindBeforeMinutes = 0,
    repeat = null,
    snoozedUntil = null,
    sourceCity = null,
    sourceZoneId = null,
)

/** Drops whatever makes no sense without, or before, the due time. */
internal fun JotTask.normalizedSchedule(): JotTask {
    val due = dueAt ?: return withoutSchedule()
    return copy(
        endAt = endAt?.takeIf { it > due },
        remindBeforeMinutes = remindBeforeMinutes.coerceAtLeast(0),
    )
}

/** A one-off new time: a duration keeps its length, a snooze is over. */
internal fun JotTask.movedTo(newDueAt: Long): JotTask {
    val old = dueAt
    return copy(
        dueAt = newDueAt,
        endAt = if (allDay || old == null) null else endAt?.let { it + (newDueAt - old) },
        allDay = false,
        snoozedUntil = null,
        repeat = repeat?.copy(monthDay = null),
    )
}

/** What finishing a jot leaves behind. [done] is the finished copy when [task] itself moved on. */
internal data class JotCompletion(val task: JotTask, val done: JotTask?)

internal object JotScheduleMath {
    /** All-day jots alert in the morning, and older clients show them at that time. */
    val AllDayAlertTime: LocalTime = LocalTime.of(9, 0)

    /** An alert this late still rings; anything later was missed. */
    const val LATE_ALERT_MS = 60_000L

    /** The zone whose wall clock the jot repeats on: 9:00 in Tokyo stays 9:00 in Tokyo. */
    fun zoneOf(task: JotTask, localZone: ZoneId): ZoneId =
        task.sourceZoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: localZone

    fun nextDate(rule: JotRepeat, from: LocalDate): LocalDate {
        val step = rule.interval.coerceIn(1, JotRepeat.MAX_INTERVAL).toLong()
        fun inMonth(month: YearMonth) =
            month.atDay((rule.monthDay ?: from.dayOfMonth).coerceIn(1, month.lengthOfMonth()))
        return when (rule.unit) {
            JotRepeatUnit.Day -> from.plusDays(step)
            JotRepeatUnit.Week -> {
                val today = from.dayOfWeek.value
                val days = rule.weekdays.filter { it in 1..7 }.ifEmpty { listOf(today) }
                val laterThisWeek = days.filter { it > today }.minOrNull()
                if (laterThisWeek != null) {
                    from.plusDays((laterThisWeek - today).toLong())
                } else {
                    from.with(DayOfWeek.MONDAY).plusWeeks(step).plusDays(days.min() - 1L)
                }
            }
            JotRepeatUnit.Month -> inMonth(YearMonth.from(from).plusMonths(step))
            JotRepeatUnit.Year -> inMonth(YearMonth.from(from).plusYears(step))
        }
    }

    /** The first day on or after [date] that [rule] allows, so "every weekday" never starts on a Sunday. */
    fun firstDate(rule: JotRepeat, date: LocalDate): LocalDate {
        val days = rule.weekdays.filter { it in 1..7 }
        if (rule.unit != JotRepeatUnit.Week || days.isEmpty()) return date
        return (0L..6L).map(date::plusDays).first { it.dayOfWeek.value in days }
    }

    /**
     * The next occurrence that is still ahead, with its checklist unticked and its note kept.
     * Occurrences that were missed entirely are skipped, so an old jot does not have to be ticked
     * off once for every day it was left.
     */
    fun nextOccurrence(
        task: JotTask,
        nowMillis: Long,
        localZone: ZoneId = ZoneId.systemDefault(),
    ): JotTask? {
        val due = task.dueAt ?: return null
        val zone = zoneOf(task, localZone)
        val start = localDateTime(due, zone)
        val rule = task.repeat?.let {
            val anchored = it.unit == JotRepeatUnit.Month || it.unit == JotRepeatUnit.Year
            if (anchored && it.monthDay == null) it.copy(monthDay = start.dayOfMonth) else it
        } ?: return null
        val today = localDateTime(nowMillis, zone).toLocalDate()

        var next = start
        // shortcut: walks one occurrence at a time, and a time a DST change skips stays shifted
        // afterwards; store the wall-clock time separately if either ever matters.
        do {
            next = nextDate(rule, next.toLocalDate()).atTime(start.toLocalTime())
            val ahead = if (task.allDay) !next.toLocalDate().isBefore(today) else millis(next, zone) > nowMillis
        } while (!ahead)

        return task.copy(
            dueAt = millis(next, zone),
            endAt = task.endAt?.let {
                millis(next + Duration.between(start, localDateTime(it, zone)), zone)
            },
            repeat = rule,
            checklist = task.checklist.map { it.copy(done = false) },
            completedAt = null,
            snoozedUntil = null,
            snoozeCount = 0,
        )
    }

    /**
     * Ticks [task] off. A repeating one moves to its next occurrence under the same id and leaves a
     * finished copy, whose id depends only on the jot and the occurrence: finishing it twice, or on
     * two devices, yields one copy.
     */
    fun complete(
        task: JotTask,
        nowMillis: Long,
        localZone: ZoneId = ZoneId.systemDefault(),
    ): JotCompletion {
        val updatedAt = maxOf(nowMillis, task.updatedAt + 1L)
        val next = nextOccurrence(task, nowMillis, localZone)
            ?: return JotCompletion(task.copy(completedAt = nowMillis, updatedAt = updatedAt), done = null)
        return JotCompletion(
            task = next.copy(updatedAt = updatedAt),
            done = task.copy(
                id = doneCopyId(task),
                completedAt = task.completedAt ?: nowMillis,
                updatedAt = updatedAt,
                repeat = null,
                snoozedUntil = null,
                pinned = false,
            ),
        )
    }

    fun doneCopyId(task: JotTask): String =
        UUID.nameUUIDFromBytes("${task.id}@${task.dueAt}".toByteArray(StandardCharsets.UTF_8)).toString()

    /**
     * When the next alert rings, or null when none is left. A snooze comes first, then the early
     * reminder, then the due time itself, which always rings: a jot due in 20 minutes with a
     * one-hour lead, or one whose lead went by while the phone was off, must not stay silent.
     */
    fun nextAlertAt(task: JotTask, nowMillis: Long): Long? {
        val due = task.dueAt?.takeIf { task.hasActiveTrigger } ?: return null
        return listOfNotNull(task.snoozedUntil, leadAlertAt(task), due)
            .firstOrNull { it >= nowMillis - LATE_ALERT_MS }
    }

    /**
     * What still has to ring once an alert has just rung: the early reminder after a snooze, and
     * always the due time after an early reminder. Skips the alert that rang a moment ago.
     */
    fun alertAfterRinging(task: JotTask, nowMillis: Long): Long? {
        val due = task.dueAt?.takeIf { task.hasActiveTrigger } ?: return null
        return listOfNotNull(leadAlertAt(task), due).firstOrNull { it > nowMillis + LATE_ALERT_MS }
    }

    fun leadAlertAt(task: JotTask): Long? = task.dueAt?.let { it - task.remindBeforeMinutes * 60_000L }

    /**
     * Snoozing a plain jot moves it, as it always has. One that repeats, lasts, or reminds early
     * keeps its due time and only rings again later; moving it would shift every later occurrence.
     */
    fun snoozeKeepsDue(task: JotTask): Boolean = task.dueAt != null &&
        (task.repeat != null || task.endAt != null || task.allDay || task.remindBeforeMinutes > 0)

    /** When the jot is over: the end of its last day, the end of its duration, or its due time. */
    fun endsAt(task: JotTask, localZone: ZoneId = ZoneId.systemDefault()): Long? {
        val last = maxOf(task.dueAt ?: return null, task.endAt ?: Long.MIN_VALUE)
        if (!task.allDay) return last
        return millis(localDateTime(last, localZone).toLocalDate().plusDays(1).atStartOfDay(), localZone)
    }

    fun localDateTime(millis: Long, zone: ZoneId): LocalDateTime =
        Instant.ofEpochMilli(millis).atZone(zone).toLocalDateTime()

    fun millis(dateTime: LocalDateTime, zone: ZoneId): Long =
        dateTime.atZone(zone).toInstant().toEpochMilli()
}

internal fun JotTask.isOverdue(nowMillis: Long, localZone: ZoneId = ZoneId.systemDefault()): Boolean =
    !isCompleted && JotScheduleMath.endsAt(this, localZone).let { it != null && it <= nowMillis }

/** Words for schedules. Nothing here is ever cut short, so every label stays brief on its own. */
internal object JotScheduleLabels {
    val LeadChoices = listOf(0, 5, 30, 60, 24 * 60)
    val AllDayLeadChoices = listOf(0, 24 * 60)

    fun lead(minutes: Int, allDay: Boolean = false): String = when {
        minutes <= 0 -> if (allDay) "On the day" else "On time"
        minutes % (24 * 60) == 0 -> count(minutes / (24 * 60), "day") + " early"
        minutes % 60 == 0 -> count(minutes / 60, "hour") + " early"
        else -> count(minutes, "minute") + " early"
    }

    fun repeat(rule: JotRepeat): String {
        val every = rule.interval.coerceAtLeast(1)
        val days = rule.weekdays.filter { it in 1..7 }.distinct().sorted()
        val head = when (rule.unit) {
            JotRepeatUnit.Day -> if (every == 1) "Daily" else "Every $every days"
            JotRepeatUnit.Month -> if (every == 1) "Monthly" else "Every $every months"
            JotRepeatUnit.Year -> if (every == 1) "Yearly" else "Every $every years"
            JotRepeatUnit.Week -> when {
                every > 1 -> "Every $every weeks"
                days == JotRepeat.EveryWeekday.weekdays -> return "Weekdays"
                else -> "Weekly"
            }
        }
        if (rule.unit != JotRepeatUnit.Week || days.isEmpty()) return head
        val names = days.joinToString(", ") { weekday(it) }
        return if (every == 1 && days.size > 1) names else "$head on $names"
    }

    fun weekday(iso: Int, style: TextStyle = TextStyle.SHORT): String =
        DayOfWeek.of(iso).getDisplayName(style, Locale.getDefault())

    /** `Tmrw 2:00 PM`, `Tmrw 2:00 PM to 3:00 PM`, `Dec 24 to Dec 26 · All day`. */
    fun whenLabel(
        schedule: JotSchedule,
        nowMillis: Long,
        twentyFourHours: Boolean,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val end = schedule.endAt
        if (schedule.allDay) {
            val first = JotTimeParser.formatDay(schedule.dueAt, nowMillis, zone)
            val last = end?.let { JotTimeParser.formatDay(it, nowMillis, zone) }
            return if (last == null || last == first) "$first · All day" else "$first to $last · All day"
        }
        val start = JotTimeParser.formatShortTime(schedule.dueAt, nowMillis, zone, twentyFourHours)
        return if (end == null) start else "$start to ${endLabel(schedule, nowMillis, twentyFourHours, zone)}"
    }

    /** The end on its own: just the time when it is on the day it started. */
    fun endLabel(
        schedule: JotSchedule,
        nowMillis: Long,
        twentyFourHours: Boolean,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val end = schedule.endAt ?: return ""
        val sameDay = JotScheduleMath.localDateTime(end, zone).toLocalDate() ==
            JotScheduleMath.localDateTime(schedule.dueAt, zone).toLocalDate()
        return when {
            schedule.allDay -> JotTimeParser.formatDay(end, nowMillis, zone)
            // Formatted relative to itself, which leaves only the clock time.
            sameDay -> JotTimeParser.formatShortTime(end, end, zone, twentyFourHours)
            else -> JotTimeParser.formatShortTime(end, nowMillis, zone, twentyFourHours)
        }
    }

    fun relative(
        schedule: JotSchedule,
        nowMillis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val end = schedule.endAt
        if (schedule.allDay) {
            val today = JotScheduleMath.localDateTime(nowMillis, zone).toLocalDate()
            val first = JotScheduleMath.localDateTime(schedule.dueAt, zone).toLocalDate()
            val last = end?.let { JotScheduleMath.localDateTime(it, zone).toLocalDate() } ?: first
            return when {
                today.isAfter(last) -> "Overdue ${ChronoUnit.DAYS.between(last, today)}d"
                !today.isBefore(first) -> "Today"
                else -> "in ${ChronoUnit.DAYS.between(today, first)}d"
            }
        }
        return when {
            end == null || nowMillis < schedule.dueAt -> JotTimeParser.formatRelativeDue(schedule.dueAt, nowMillis)
            nowMillis < end -> "Ends " + JotTimeParser.formatRelativeDue(end, nowMillis).replace("Due now", "now")
            else -> JotTimeParser.formatRelativeDue(end, nowMillis)
        }
    }

    /** One line with everything that is not the default. */
    fun summary(
        schedule: JotSchedule,
        nowMillis: Long,
        twentyFourHours: Boolean,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String = listOfNotNull(
        whenLabel(schedule, nowMillis, twentyFourHours, zone),
        relative(schedule, nowMillis, zone),
        schedule.repeat?.let(::repeat),
        schedule.remindBeforeMinutes.takeIf { it > 0 }?.let { lead(it, schedule.allDay) },
    ).joinToString(" · ")

    private fun count(n: Int, unit: String) = if (n == 1) "1 $unit" else "$n ${unit}s"
}
