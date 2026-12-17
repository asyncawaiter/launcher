package de.mm20.launcher2.ui.launcher.search.command

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSettingsVerbTest {

    private val apps = listOf(
        InstalledApp("com.whatsapp", "WhatsApp"),
        InstalledApp("com.whatsapp.w4b", "WhatsApp Business"),
        InstalledApp("com.google.android.apps.maps", "Maps"),
        InstalledApp("com.google.android.apps.nbu.paisa.user", "Google Pay"),
        InstalledApp("com.phonepe.app", "PhonePe"),
        InstalledApp("org.telegram.messenger", "Telegram"),
    )

    @Test
    fun `reads the last word as the page`() {
        assertEquals(AppVerbQuery("whatsapp", AppSettingsVerb.Notifications), AppSettingsVerbs.parse("whatsapp notif"))
        assertEquals(AppVerbQuery("maps", AppSettingsVerb.Permissions), AppSettingsVerbs.parse("  maps   PERMS "))
        assertEquals(AppVerbQuery("google pay", AppSettingsVerb.Storage), AppSettingsVerbs.parse("google pay cache"))
        assertEquals(AppVerbQuery("telegram", AppSettingsVerb.Battery), AppSettingsVerbs.parse("telegram battery"))
        assertEquals(AppVerbQuery("phonepe", AppSettingsVerb.Info), AppSettingsVerbs.parse("phonepe info"))
    }

    @Test
    fun `needs both an app and a page`() {
        assertNull(AppSettingsVerbs.parse("notifications"))
        assertNull(AppSettingsVerbs.parse("whatsapp"))
        assertNull(AppSettingsVerbs.parse("whatsapp web"))
        assertNull(AppSettingsVerbs.parse("w notif"))
        assertNull(AppSettingsVerbs.parse(""))
        // The page is the last word, never the first.
        assertNull(AppSettingsVerbs.parse("battery whatsapp"))
    }

    @Test
    fun `every spelling of a page is recognised`() {
        AppSettingsVerb.entries.forEach { verb ->
            verb.words.forEach { word ->
                assertEquals(verb, AppSettingsVerb.byWord(word))
                assertEquals(verb, AppSettingsVerb.byWord(word.uppercase()))
            }
        }
        assertNull(AppSettingsVerb.byWord("settings"))
    }

    @Test
    fun `only the notification and info pages open directly`() {
        assertTrue(AppSettingsVerb.Notifications.opensExactPage)
        assertTrue(AppSettingsVerb.Info.opensExactPage)
        assertFalse(AppSettingsVerb.Permissions.opensExactPage)
        assertFalse(AppSettingsVerb.Storage.opensExactPage)
        assertFalse(AppSettingsVerb.Battery.opensExactPage)
    }

    @Test
    fun `the exact app comes before longer names that start the same`() {
        val matches = AppSettingsVerbs.match("whatsapp notif", apps)
        assertEquals(listOf("com.whatsapp", "com.whatsapp.w4b"), matches.map { it.app.packageName })
        assertTrue(matches.all { it.verb == AppSettingsVerb.Notifications })
    }

    @Test
    fun `matches the start of a name or of one of its words`() {
        assertEquals(listOf("Telegram"), AppSettingsVerbs.match("tele perms", apps).map { it.app.label })
        assertEquals(listOf("Google Pay"), AppSettingsVerbs.match("pay storage", apps).map { it.app.label })
        assertEquals(listOf("Google Pay"), AppSettingsVerbs.match("google pay battery", apps).map { it.app.label })
    }

    @Test
    fun `a loose match is not enough for a settings page`() {
        assertTrue(AppSettingsVerbs.match("gram notif", apps).isEmpty())
        assertTrue(AppSettingsVerbs.match("signal notif", apps).isEmpty())
        assertTrue(AppSettingsVerbs.match("whatsapp", apps).isEmpty())
    }

    @Test
    fun `lists each app once and no more than the limit`() {
        val many = (1..6).map { InstalledApp("pkg.$it", "Notes $it") } + InstalledApp("pkg.1", "Notes 1")
        val matches = AppSettingsVerbs.match("notes info", many)
        assertEquals(AppSettingsVerbs.MaxMatches, matches.size)
        assertEquals(listOf("Notes 1", "Notes 2", "Notes 3"), matches.map { it.app.label })
        assertEquals(1, AppSettingsVerbs.match("notes info", many, limit = 1).size)
    }
}
