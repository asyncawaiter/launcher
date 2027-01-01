package de.mm20.launcher2.preferences.migrations

import de.mm20.launcher2.preferences.LauncherSettingsData
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Migration10Test {
    private fun version9(vararg dock: String) = LauncherSettingsData().copy(schemaVersion = 9, dockApps = dock.toList())

    @Test
    fun switchesJoinTheEndOfAnExistingDockOnce() = runBlocking {
        val migrated = Migration10().migrate(version9("app://a", "app://b"))
        assertEquals(
            listOf("app://a", "app://b", "toggle://wireless_debugging", "toggle://usb_debugging"),
            migrated.dockApps,
        )
        assertTrue(Migration10().shouldMigrate(version9("app://a")))
        assertFalse(Migration10().shouldMigrate(migrated))
    }

    @Test
    fun anEmptyDockStaysEmpty() = runBlocking {
        assertTrue(Migration10().migrate(version9()).dockApps.isEmpty())
    }
}
