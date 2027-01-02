package de.mm20.launcher2.preferences.migrations

import de.mm20.launcher2.preferences.LauncherSettingsData
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Migration12Test {
    private fun version11(vararg dock: String) = LauncherSettingsData().copy(schemaVersion = 11, dockApps = dock.toList())

    @Test
    fun bankingModeJoinsTheDockOnceAndTheOldUsbSwitchLeaves() = runBlocking {
        val before = version11("app://a", "toggle://usb_debugging", "toggle://wireless_debugging")
        val migrated = Migration12().migrate(before)
        assertEquals(listOf("app://a", "toggle://wireless_debugging", "toggle://banking_mode"), migrated.dockApps)
        assertTrue(Migration12().shouldMigrate(before))
        assertFalse(Migration12().shouldMigrate(migrated))
    }

    @Test
    fun anEmptyDockStaysEmpty() = runBlocking {
        assertTrue(Migration12().migrate(version11()).dockApps.isEmpty())
    }
}
