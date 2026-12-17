package de.mm20.launcher2.calendar.providers

import android.content.ContentUris
import android.content.Context
import android.provider.CalendarContract
import androidx.core.database.getStringOrNull
import de.mm20.launcher2.permissions.PermissionGroup
import de.mm20.launcher2.search.CalendarEvent
import de.mm20.launcher2.search.calendar.CalendarListType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar

class AndroidCalendarProvider(
    private val context: Context,
): CalendarProvider {
    override suspend fun search(
        query: String?,
        from: Long,
        to: Long,
        excludedCalendars: List<String>,
        excludeAllDayEvents: Boolean,
        allowNetwork: Boolean
    ): List<CalendarEvent> {
        return withContext(Dispatchers.IO) {
            val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
            ContentUris.appendId(builder, from)
            ContentUris.appendId(builder, to)
            val uri = builder.build()
            val projection = arrayOf(
                CalendarContract.Instances.EVENT_ID,
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END,
                CalendarContract.Instances.ALL_DAY,
                CalendarContract.Instances.DISPLAY_COLOR,
                CalendarContract.Instances.EVENT_LOCATION,
                CalendarContract.Instances.CALENDAR_ID,
                CalendarContract.Instances.DESCRIPTION,
                CalendarContract.Instances.CALENDAR_DISPLAY_NAME,
            )
            val selection = mutableListOf<String>()
            if (query != null) {
                selection.add(
                    "(${CalendarContract.Instances.TITLE} LIKE ? OR ${CalendarContract.Instances.EVENT_LOCATION} LIKE ?)"
                )
            }
            if (excludedCalendars.isNotEmpty()) selection.add("${CalendarContract.Instances.CALENDAR_ID} NOT IN (${excludedCalendars.joinToString()})")
            if (excludeAllDayEvents) selection.add("${CalendarContract.Instances.ALL_DAY} = 0")
            val selArgs = if (query != null) arrayOf("%$query%", "%$query%") else null
            val sort = "${CalendarContract.Instances.BEGIN} ASC"
            val events = mutableListOf<AndroidCalendarEvent>()
            context.contentResolver.query(
                uri,
                projection,
                selection.joinToString(separator = " AND "),
                selArgs,
                sort
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val allday = cursor.getInt(4) > 0
                    val begin = cursor.getLong(2)

                    val tzOffset = if (allday) {
                        Calendar.getInstance().timeZone.getOffset(begin)
                    } else {
                        0
                    }
                    events += AndroidCalendarEvent(
                        label = cursor.getStringOrNull(1) ?: continue,
                        id = cursor.getLong(0),
                        color = cursor.getInt(5),
                        startTime = begin - tzOffset,
                        endTime = cursor.getLong(3) - tzOffset - if (allday) 1 else 0,
                        allDay = allday,
                        location = cursor.getStringOrNull(6) ?: "",
                        attendees = emptyList(),
                        description = cursor.getStringOrNull(8)
                            ?: "",
                        calendarId = cursor.getLong(7),
                        calendarName = cursor.getStringOrNull(9)
                    )
                }
            } ?: return@withContext emptyList()

            // A search spans years, so a repeating event would otherwise fill the whole list.
            val selected = if (query == null) events else {
                nearestInstances(
                    events,
                    now = System.currentTimeMillis(),
                    limit = MaxSearchResults,
                    eventId = { it.id },
                    start = { it.startTime },
                    end = { it.endTime },
                )
            }
            val attendees = attendeesOf(selected.mapTo(mutableSetOf()) { it.id })
            selected.map { event ->
                attendees[event.id]?.let { event.copy(attendees = it) } ?: event
            }
        }
    }

    /** The attendees of every given event, by event id. */
    private fun attendeesOf(eventIds: Set<Long>): Map<Long, List<String>> {
        val attendees = mutableMapOf<Long, MutableList<String>>()
        for (ids in eventIds.chunked(AttendeeBatchSize)) {
            context.contentResolver.query(
                CalendarContract.Attendees.CONTENT_URI,
                arrayOf(
                    CalendarContract.Attendees.EVENT_ID,
                    CalendarContract.Attendees.ATTENDEE_NAME,
                    CalendarContract.Attendees.ATTENDEE_EMAIL
                ),
                "${CalendarContract.Attendees.EVENT_ID} IN (${ids.joinToString()})",
                null,
                "${CalendarContract.Attendees.ATTENDEE_NAME} COLLATE NOCASE ASC"
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val name = cursor.getStringOrNull(1).takeUnless { it.isNullOrBlank() }
                        ?: cursor.getStringOrNull(2)
                        ?: continue
                    attendees.getOrPut(cursor.getLong(0)) { mutableListOf() }.add(name)
                }
            }
        }
        return attendees
    }

    suspend fun get(id: Long): CalendarEvent? = withContext(Dispatchers.IO) {
        val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(builder, System.currentTimeMillis())
        ContentUris.appendId(builder, System.currentTimeMillis() + 63072000000L)
        val uri = builder.build()
        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.DISPLAY_COLOR,
            CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.CALENDAR_ID,
            CalendarContract.Instances.DESCRIPTION,
            CalendarContract.Instances.CALENDAR_DISPLAY_NAME,
        )
        val selection = CalendarContract.Instances.EVENT_ID + " = ?"
        val selArgs = arrayOf(id.toString())
        val cursor = context.contentResolver.query(uri, projection, selection, selArgs, null)
            ?: return@withContext null
        if (cursor.moveToNext()) {
            val title = cursor.getStringOrNull(1) ?: ""
            val begin = cursor.getLong(2)
            val end = cursor.getLong(3)
            val allday = cursor.getInt(4) != 0
            val color = cursor.getInt(5)
            val location = cursor.getStringOrNull(6)
            val calendar = cursor.getLong(7)
            val description = cursor.getStringOrNull(8)
            val calendarName = cursor.getStringOrNull(9)
            cursor.close()
            val proj = arrayOf(
                CalendarContract.Attendees.EVENT_ID,
                CalendarContract.Attendees.ATTENDEE_NAME,
                CalendarContract.Attendees.ATTENDEE_EMAIL
            )
            val sel = "${CalendarContract.Attendees.EVENT_ID} = $id"
            val s = "${CalendarContract.Attendees.ATTENDEE_NAME} COLLATE NOCASE ASC"
            val cur = context.contentResolver.query(
                CalendarContract.Attendees.CONTENT_URI,
                proj, sel, null, s
            ) ?: return@withContext null
            val attendees = mutableListOf<String>()
            while (cur.moveToNext()) {
                attendees.add(
                    cur.getStringOrNull(1).takeUnless { it.isNullOrBlank() }
                        ?: cur.getStringOrNull(2)
                        ?: continue
                )
            }
            cur.close()
            val tzOffset = if (allday) {
                Calendar.getInstance().timeZone.getOffset(begin)
            } else {
                0
            }
            return@withContext AndroidCalendarEvent(
                label = title,
                id = id,
                color = color,
                startTime = begin - tzOffset,
                endTime = end - tzOffset - if (allday) 1 else 0,
                allDay = allday,
                location = location ?: "",
                attendees = attendees,
                description = description,
                calendarId = calendar,
                calendarName = calendarName
            )
        }
        cursor.close()
        return@withContext null
    }

    override suspend fun getCalendarLists(): List<CalendarList> {
        return withContext(Dispatchers.IO) {
            val calendars = mutableListOf<CalendarList>()
            val uri = CalendarContract.Calendars.CONTENT_URI
            val proj = arrayOf(
                CalendarContract.Calendars._ID,
                CalendarContract.Calendars.NAME,
                CalendarContract.Calendars.ACCOUNT_NAME,
                CalendarContract.Calendars.CALENDAR_COLOR,
                CalendarContract.Calendars.VISIBLE,
                CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            )
            val cursor = context.contentResolver.query(uri, proj, null, null, null)
                ?: return@withContext emptyList()
            while (cursor.moveToNext()) {
                try {
                    calendars.add(
                        CalendarList(
                            id = "local:${cursor.getLong(0)}",
                            name = cursor.getStringOrNull(5) ?: cursor.getStringOrNull(1) ?: "",
                            owner = cursor.getStringOrNull(2),
                            color = cursor.getInt(3),
                            types = listOf(CalendarListType.Calendar),
                            providerId = "local",
                        )
                    )
                } catch (e: NullPointerException) {
                    continue
                }
            }
            cursor.close()
            calendars.sortBy { it.owner }
            return@withContext calendars
        }
    }

    override val namespace: String = "local"

    private companion object {
        const val MaxSearchResults = 20
        const val AttendeeBatchSize = 400
    }
}

/**
 * Reduces [instances] to one per event and puts what is coming up first: events that have not
 * ended yet by start time, then past events from the most recent backwards. A repeating event is
 * represented by its next instance, or by its latest one when it is over.
 */
internal fun <T> nearestInstances(
    instances: List<T>,
    now: Long,
    limit: Int,
    eventId: (T) -> Long,
    start: (T) -> Long,
    end: (T) -> Long,
): List<T> {
    val (current, past) = instances.partition { end(it) >= now }
    return (current.sortedBy(start) + past.sortedByDescending(start))
        .distinctBy(eventId)
        .take(limit)
}
