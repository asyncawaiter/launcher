package de.mm20.launcher2.preferences.migrations

import de.mm20.launcher2.preferences.LauncherSettingsData
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Migration11Test {
    @Test
    fun onlyTheUsbSwitchLeavesTheDockOnce() = runBlocking {
        val before = LauncherSettingsData().copy(
            schemaVersion = 10,
            dockApps = listOf("app://a", "toggle://usb_debugging", "toggle://wireless_debugging", "app://b"),
        )
        val migrated = Migration11().migrate(before)
        assertEquals(listOf("app://a", "toggle://wireless_debugging", "app://b"), migrated.dockApps)
        assertTrue(Migration11().shouldMigrate(before))
        assertFalse(Migration11().shouldMigrate(migrated))
    }
}
