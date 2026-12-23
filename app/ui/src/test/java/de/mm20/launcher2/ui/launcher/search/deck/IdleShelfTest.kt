package de.mm20.launcher2.ui.launcher.search.deck

import de.mm20.launcher2.ui.launcher.search.IdleShelf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IdleShelfTest {

    @Test
    fun `resolveActiveIdleShelf collapses automatically when requested backing data is empty`() {
        assertNull(resolveActiveIdleShelf(null, hasRecents = true, hasNow = true, hasOtps = false))
        assertEquals(IdleShelf.Recents, resolveActiveIdleShelf(IdleShelf.Recents, hasRecents = true, hasNow = false))
        assertNull(resolveActiveIdleShelf(IdleShelf.Recents, hasRecents = false, hasNow = true))
        assertEquals(IdleShelf.Now, resolveActiveIdleShelf(IdleShelf.Now, hasRecents = false, hasNow = true))
        assertNull(resolveActiveIdleShelf(IdleShelf.Now, hasRecents = true, hasNow = false))
    }

    @Test
    fun `resolveActiveIdleShelf auto-expands Now when active OTP codes exist unless manually dismissed`() {
        assertEquals(
            IdleShelf.Now,
            resolveActiveIdleShelf(null, hasRecents = true, hasNow = true, hasOtps = true, dismissedAuto = false),
        )
        assertNull(
            resolveActiveIdleShelf(null, hasRecents = true, hasNow = true, hasOtps = true, dismissedAuto = true),
        )
        // Explicit user tap overrides auto-expand
        assertEquals(
            IdleShelf.Recents,
            resolveActiveIdleShelf(IdleShelf.Recents, hasRecents = true, hasNow = true, hasOtps = true, dismissedAuto = false),
        )
        // Meeting-only (no OTP) stays collapsed at rest
        assertNull(
            resolveActiveIdleShelf(null, hasRecents = true, hasNow = true, hasOtps = false, dismissedAuto = false),
        )
    }

    @Test
    fun `summarizeNowPill reports live meetings, upcoming countdowns, and OTP counts`() {
        val now = 1_000_000L

        assertNull(summarizeNowPill(otpCount = 0, meetingStartMillis = null, nowMillis = now))

        val otpOnly = summarizeNowPill(otpCount = 2, meetingStartMillis = null, nowMillis = now)!!
        assertEquals(NowPillTone.Signal, otpOnly.tone)
        assertFalse(otpOnly.liveMeeting)
        assertNull(otpOnly.meetingMinutes)
        assertEquals(2, otpOnly.otpCount)

        // 20 seconds away rounds up to 1 min (not live yet)
        val upcoming = summarizeNowPill(otpCount = 0, meetingStartMillis = now + 20_000L, nowMillis = now)!!
        assertEquals(NowPillTone.Signal, upcoming.tone)
        assertFalse(upcoming.liveMeeting)
        assertEquals(1, upcoming.meetingMinutes)

        // Started 2 minutes ago -> live emerald tone
        val live = summarizeNowPill(otpCount = 1, meetingStartMillis = now - 120_000L, nowMillis = now)!!
        assertEquals(NowPillTone.Live, live.tone)
        assertTrue(live.liveMeeting)
        assertEquals(1, live.otpCount)
    }
}
