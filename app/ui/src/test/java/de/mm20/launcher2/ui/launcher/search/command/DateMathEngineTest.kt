package de.mm20.launcher2.ui.launcher.search.command

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class DateMathEngineTest {

    /** A Thursday. */
    private val today = LocalDate.of(2026, 12, 17)

    private fun parse(query: String) = DateMathEngine.parse(query, today)

    @Test
    fun `counts forward from today`() {
        val result = parse("90 days from now")!!
        assertEquals("Wed, Mar 17, 2027", result.headline)
        assertEquals("90 days from today", result.caption)
        assertEquals("12 weeks, 6 days", result.detail)
        assertEquals("Wed, Mar 17, 2027", result.copyText)

        assertEquals("Thu, Jan 7, 2027", parse("in 3 weeks")!!.headline)
        assertEquals("21 days", parse("in 3 weeks")!!.detail)
        assertEquals("Fri, Dec 18, 2026", parse("a day from today")!!.headline)
    }

    @Test
    fun `counts back from today`() {
        val result = parse("2 weeks ago")!!
        assertEquals("Thu, Dec 3, 2026", result.headline)
        assertEquals("2 weeks ago", result.caption)
        assertEquals("Tue, Nov 17, 2026", parse("1 month ago")!!.headline)
    }

    @Test
    fun `counts from a named date`() {
        val after = parse("30 days after Jan 1")!!
        assertEquals("Sat, Jan 31, 2026", after.headline)
        assertEquals("30 days after Thu, Jan 1, 2026", after.caption)
        assertEquals("Fri, Dec 18, 2026", parse("1 week before christmas")!!.headline)
    }

    @Test
    fun `measures the days until a date`() {
        val result = parse("days until Dec 25")!!
        assertEquals("8 days", result.headline)
        assertEquals("until Fri, Dec 25, 2026", result.caption)
        assertEquals("1 week, 1 day", result.detail)
        assertEquals("8 days", result.copyText)
    }

    @Test
    fun `a date that has passed this year means next year when counting down`() {
        val result = parse("days until Mar 1")!!
        assertEquals("74 days", result.headline)
        assertEquals("until Mon, Mar 1, 2027", result.caption)
    }

    @Test
    fun `measures the time since a date`() {
        val result = parse("weeks since Dec 1")!!
        assertEquals("2 weeks, 2 days", result.headline)
        assertEquals("since Tue, Dec 1, 2026", result.caption)
        assertEquals("16 days", result.detail)

        // A date still ahead this year was last seen the year before.
        assertEquals("since Thu, Dec 25, 2025", parse("days since christmas")!!.caption)
    }

    @Test
    fun `measures between two dates in either order`() {
        val forward = parse("days between Mar 1 and Apr 15")!!
        assertEquals("45 days", forward.headline)
        assertEquals("6 weeks, 3 days", forward.detail)
        assertEquals(forward.headline, parse("days between Apr 15 and Mar 1")!!.headline)
        assertEquals("1 month, 14 days", parse("months between 2026-03-01 and 2026-04-15")!!.headline)
    }

    @Test
    fun `names the weekday of a date`() {
        val result = parse("what day is Jul 4 2026?")!!
        assertEquals("Saturday", result.headline)
        assertEquals("Jul 4, 2026", result.caption)
        assertEquals("166 days ago", result.detail)
        assertEquals("Saturday, Jul 4, 2026", result.copyText)
    }

    @Test
    fun `today is not a span`() {
        val result = parse("days until today")!!
        assertEquals("Today", result.headline)
        assertNull(result.detail)
    }

    @Test
    fun `reads dates written day first and with ordinals`() {
        assertEquals("8 days", parse("days until 25th December")!!.headline)
        assertEquals("8 days", parse("days until 25 dec 2026")!!.headline)
        assertNotNull(parse("how many days until new year's eve"))
    }

    @Test
    fun `leaves ordinary searches alone`() {
        assertNull(parse("days"))
        assertNull(parse("in the days"))
        assertNull(parse("days until payday"))
        assertNull(parse("90 days"))
        assertNull(parse("since you asked"))
        assertNull(parse("0 days from now"))
        assertNull(parse("days until Feb 30 2027"))
        assertNull(parse("whatsapp"))
    }
}
