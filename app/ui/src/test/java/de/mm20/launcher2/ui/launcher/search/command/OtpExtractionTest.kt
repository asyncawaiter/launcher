package de.mm20.launcher2.ui.launcher.search.command

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OtpExtractionTest {

    @Test
    fun `extracts standard 6-digit and hyphenated OTP codes`() {
        assertEquals(
            "482913",
            NotificationAlertEngine.extractOtpCode("GitHub", "Your verification code is 482913."),
        )
        assertEquals(
            "739204",
            NotificationAlertEngine.extractOtpCode("Google", "G-739-204 is your Google verification code."),
        )
        assertEquals(
            "918273",
            NotificationAlertEngine.extractOtpCode("Bank Alert", "Use OTP 918 273 to authorize your login."),
        )
    }

    @Test
    fun `picks code closest to OTP keyword instead of earlier order number`() {
        assertEquals(
            "849201",
            NotificationAlertEngine.extractOtpCode(
                "Acme",
                "Order #123456 confirmation: enter verification code 849201 to sign in.",
            ),
        )
    }

    @Test
    fun `skips calendar invitation dial-in PIN false positives`() {
        assertNull(
            NotificationAlertEngine.extractOtpCode(
                "Dave Chookaszian",
                "Updated invitation: [Internal] Daily Standup. Dial +1 415-555-0199 PIN: 541897#",
            ),
        )
    }

    @Test
    fun `skips years and phone numbers`() {
        assertNull(
            NotificationAlertEngine.extractOtpCode(
                "Security",
                "Please confirm your account for 2026 by calling +1 415-555-0199.",
            ),
        )
    }
}
