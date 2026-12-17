package de.mm20.launcher2.calendar.providers

import org.junit.Assert.assertEquals
import org.junit.Test

class NearestInstancesTest {

    private data class Instance(val event: Long, val start: Long, val end: Long = start + 30)

    private val now = 1_000L

    private fun nearest(vararg instances: Instance, limit: Int = 20) = nearestInstances(
        instances.toList(),
        now = now,
        limit = limit,
        eventId = { it.event },
        start = { it.start },
        end = { it.end },
    )

    @Test
    fun `upcoming events come before past ones`() {
        val past = Instance(event = 1, start = 100)
        val soon = Instance(event = 2, start = 1_100)
        val later = Instance(event = 3, start = 5_000)

        assertEquals(listOf(soon, later, past), nearest(past, later, soon))
    }

    @Test
    fun `past events are listed from the most recent backwards`() {
        val old = Instance(event = 1, start = 100)
        val recent = Instance(event = 2, start = 900)

        assertEquals(listOf(recent, old), nearest(old, recent))
    }

    @Test
    fun `a repeating event is shown once, as its next instance`() {
        val yesterday = Instance(event = 7, start = 200)
        val next = Instance(event = 7, start = 1_200)
        val afterNext = Instance(event = 7, start = 2_200)

        assertEquals(listOf(next), nearest(yesterday, next, afterNext))
    }

    @Test
    fun `a finished repeating event is shown as its latest instance`() {
        val first = Instance(event = 7, start = 100)
        val last = Instance(event = 7, start = 800)

        assertEquals(listOf(last), nearest(first, last))
    }

    @Test
    fun `an event in progress counts as upcoming`() {
        val ongoing = Instance(event = 1, start = 990, end = 1_050)
        val past = Instance(event = 2, start = 900, end = 950)

        assertEquals(listOf(ongoing, past), nearest(past, ongoing))
    }

    @Test
    fun `the limit keeps the nearest events`() {
        val past = Instance(event = 1, start = 100)
        val soon = Instance(event = 2, start = 1_100)
        val later = Instance(event = 3, start = 5_000)

        assertEquals(listOf(soon, later), nearest(past, soon, later, limit = 2))
    }
}
