package de.mm20.launcher2.ui.launcher.search.now

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MeetingLinksTest {

    @Test
    fun `finds links from the common providers`() {
        assertEquals(
            "https://meet.google.com/abc-defg-hij",
            MeetingLinks.find("Join: https://meet.google.com/abc-defg-hij."),
        )
        assertEquals(
            "https://acme.zoom.us/j/123456789?pwd=xyz",
            MeetingLinks.find(null, "Room 4 / https://acme.zoom.us/j/123456789?pwd=xyz"),
        )
        assertEquals(
            "https://teams.microsoft.com/l/meetup-join/19%3ameeting",
            MeetingLinks.find("<a href=\"https://teams.microsoft.com/l/meetup-join/19%3ameeting\">Join</a>"),
        )
        assertEquals(
            "https://acme.webex.com/meet/rohit",
            MeetingLinks.find("", "https://acme.webex.com/meet/rohit"),
        )
    }

    @Test
    fun `ignores other links`() {
        assertNull(MeetingLinks.find("Agenda: https://docs.google.com/document/d/1", "Room 4"))
        assertNull(MeetingLinks.find(null, ""))
    }

    @Test
    fun `the first text wins`() {
        assertEquals(
            "https://zoom.us/j/1",
            MeetingLinks.find("https://zoom.us/j/1", "https://meet.google.com/abc"),
        )
    }
}
