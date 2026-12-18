package de.mm20.launcher2.preferences.migrations

import de.mm20.launcher2.preferences.LauncherSettingsData
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Migration8Test {

    private val migration = Migration8()

    private fun version7(googleBar: Boolean = true) = LauncherSettingsData().copy(
        schemaVersion = 7,
        homeScreenGoogleBar = googleBar,
    )

    @Test
    fun disablesHomeScreenGoogleBarAndBumpsToEight() = runBlocking {
        val migrated = migration.migrate(version7(googleBar = true))
        assertEquals(8, migrated.schemaVersion)
        assertFalse(migrated.homeScreenGoogleBar)
    }

    @Test
    fun onlyMigratesSchemasOlderThanEight() = runBlocking {
        assertTrue(migration.shouldMigrate(version7()))
        val reenabledOnV8 = LauncherSettingsData().copy(schemaVersion = 8, homeScreenGoogleBar = true)
        assertFalse(migration.shouldMigrate(reenabledOnV8))
        assertTrue(reenabledOnV8.homeScreenGoogleBar)
    }

    @Test
    fun newInstallStartsOnVersionEightWithGoogleBarOff() {
        val fresh = LauncherSettingsData()
        assertEquals(8, fresh.schemaVersion)
        assertFalse(fresh.homeScreenGoogleBar)
    }
}
