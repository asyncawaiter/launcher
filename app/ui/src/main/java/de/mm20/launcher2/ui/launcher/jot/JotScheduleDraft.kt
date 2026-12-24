package de.mm20.launcher2.ui.launcher.jot

import androidx.compose.runtime.Immutable
import de.mm20.launcher2.ui.launcher.search.command.TimezoneEngine
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

internal enum class JotDatePreset(val label: String) {
    Today("Today"),
    Tomorrow("Tomorrow"),
    NextWeek("+7 days"),
    Tonight("Tonight"),
}

/**
 * What the scheduler shows while it is open: wall-clock times in [zone]. Switching the mode, the
 * zone or "All day" back and forth never loses what was entered; [toSchedule] picks what counts.
 */
@Immutable
internal data class JotScheduleDraft(
    val start: LocalDateTime,
    val end: LocalDateTime,
    val zone: ZoneId,
    val city: String? = null,
    val duration: Boolean = false,
    val allDay: Boolean = false,
    val remindBeforeMinutes: Int = 0,
    val repeat: JotRepeat? = null,
) {
    private val length: Duration get() = Duration.between(start, end)

    val isAllDay: Boolean get() = duration && allDay

    /** The last day shown as selected. */
    val lastDate: LocalDate get() = if (duration) end.toLocalDate() else start.toLocalDate()

    /** Moves the start and takes the end along, so a duration keeps its length. */
    fun withStart(next: LocalDateTime): JotScheduleDraft = copy(
        start = next,
        end = next + length,
        // The day a monthly jot returns to was the old date's.
        repeat = if (next.toLocalDate() == start.toLocalDate()) repeat else repeat?.copy(monthDay = null),
    )

    fun withStartDate(date: LocalDate) =
        withStart((repeat?.let { JotScheduleMath.firstDate(it, date) } ?: date).atTime(start.toLocalTime()))

    fun withStartTime(time: LocalTime) = withStart(start.toLocalDate().atTime(time))

    /** An end day before the start pulls the start back with it. */
    fun withEndDate(date: LocalDate): JotScheduleDraft {
        val next = date.atTime(end.toLocalTime())
        return when {
            date.isBefore(start.toLocalDate()) -> withStart(next - length)
            next.isAfter(start) -> copy(end = next)
            else -> copy(end = start.plusHours(1))
        }
    }

    /** An end time at or before the start is the next morning: 10 PM to 2 AM. */
    fun withEndTime(time: LocalTime): JotScheduleDraft {
        val next = end.toLocalDate().atTime(time)
        return copy(end = if (next.isAfter(start)) next else start.toLocalDate().plusDays(1).atTime(time))
    }

    /** Picks the rule and, when the day does not fit it, the first day that does. */
    fun withRepeat(rule: JotRepeat?): JotScheduleDraft = copy(repeat = rule).withStartDate(start.toLocalDate())

    fun withPreset(preset: JotDatePreset, nowMillis: Long): JotScheduleDraft {
        val now = JotScheduleMath.localDateTime(nowMillis, zone)
        val today = now.toLocalDate()
        val next = when (preset) {
            JotDatePreset.Today -> {
                val sameTime = today.atTime(start.toLocalTime())
                val soon = nextFullHour(now)
                if (sameTime.isAfter(now) || soon.toLocalDate() != today) sameTime else soon
            }
            JotDatePreset.Tomorrow -> today.plusDays(1).atTime(start.toLocalTime())
            JotDatePreset.NextWeek -> today.plusDays(7).atTime(start.toLocalTime())
            JotDatePreset.Tonight ->
                JotScheduleMath.localDateTime(JotTimeParser.tonightMillis(nowMillis, zone), zone)
        }
        return withStart(next).withStartDate(next.toLocalDate())
    }

    /** A pick from the World Clock app: an exact instant, seen from the city it was picked in. */
    fun withInstant(millis: Long, zoneId: String?, city: String?): JotScheduleDraft {
        val zone = zoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: zone
        return copy(zone = zone, city = city, allDay = false).withStart(JotScheduleMath.localDateTime(millis, zone))
    }

    fun toSchedule(localZone: ZoneId = ZoneId.systemDefault()): JotSchedule {
        if (isAllDay) {
            fun alert(date: LocalDate) = JotScheduleMath.millis(date.atTime(JotScheduleMath.AllDayAlertTime), localZone)
            return JotSchedule(
                dueAt = alert(start.toLocalDate()),
                endAt = end.toLocalDate().takeIf { it.isAfter(start.toLocalDate()) }?.let(::alert),
                allDay = true,
                // Minutes before the morning alert mean nothing; whole days do.
                remindBeforeMinutes = remindBeforeMinutes / MINUTES_PER_DAY * MINUTES_PER_DAY,
                repeat = repeat,
            )
        }
        val abroad = zone.id != localZone.id
        return JotSchedule(
            dueAt = JotScheduleMath.millis(start, zone),
            endAt = if (duration) JotScheduleMath.millis(end, zone) else null,
            remindBeforeMinutes = remindBeforeMinutes,
            repeat = repeat,
            sourceCity = if (abroad) city ?: JotZones.city(zone.id) else null,
            sourceZoneId = if (abroad) zone.id else null,
        )
    }

    companion object {
        private const val MINUTES_PER_DAY = 24 * 60

        fun from(
            schedule: JotSchedule?,
            nowMillis: Long,
            localZone: ZoneId = ZoneId.systemDefault(),
        ): JotScheduleDraft {
            if (schedule == null) {
                val start = nextFullHour(JotScheduleMath.localDateTime(nowMillis, localZone))
                return JotScheduleDraft(start = start, end = start.plusHours(1), zone = localZone)
            }
            val zone = schedule.sourceZoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: localZone
            val start = JotScheduleMath.localDateTime(schedule.dueAt, zone)
            return JotScheduleDraft(
                start = start,
                end = schedule.endAt?.let { JotScheduleMath.localDateTime(it, zone) } ?: start.plusHours(1),
                zone = zone,
                city = schedule.sourceCity,
                duration = schedule.allDay || schedule.endAt != null,
                allDay = schedule.allDay,
                remindBeforeMinutes = schedule.remindBeforeMinutes,
                repeat = schedule.repeat,
            )
        }

        private fun nextFullHour(now: LocalDateTime) = now.truncatedTo(ChronoUnit.HOURS).plusHours(1)
    }
}

internal object JotZones {
    data class Place(val zoneId: String, val city: String)

    fun city(zoneId: String): String = zoneId.substringAfterLast('/').replace('_', ' ')

    fun offset(zone: ZoneId, atMillis: Long): String {
        val id = zone.rules.getOffset(Instant.ofEpochMilli(atMillis)).id
        if (id == "Z") return "GMT"
        // "+05:30" as "+5:30", "-05:00" as "-5".
        return "GMT" + id.replace(Regex("^([+-])0"), "$1").removeSuffix(":00")
    }

    /** Matches a city, a country or region in the zone id, an abbreviation, or an offset like `+5:30`. */
    fun search(query: String, atMillis: Long): List<Place> {
        val clean = query.trim()
        val all = TimezoneEngine.places
        val named = TimezoneEngine.placeNamed(clean)
        val matches = when {
            clean.isEmpty() -> all
            clean.first() in "+-" -> all.filter { (id, _) ->
                offset(ZoneId.of(id), atMillis).removePrefix("GMT").startsWith(clean)
            }
            else -> all.filter { (id, name) ->
                name.contains(clean, ignoreCase = true) || id.replace('_', ' ').contains(clean, ignoreCase = true)
            }.sortedByDescending { (_, name) -> name.startsWith(clean, ignoreCase = true) }
        }
        return (listOfNotNull(named) + matches).distinct().map { (id, name) -> Place(id, name) }
    }
}
