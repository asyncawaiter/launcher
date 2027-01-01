package de.mm20.launcher2.preferences.migrations

import androidx.datastore.core.DataMigration
import de.mm20.launcher2.preferences.LauncherSettingsData

/**
 * Takes the USB debugging switch back out of the dock once. Turning USB debugging off also stops
 * wireless debugging, so it is only there for those who add it from the dock setup.
 */
internal class Migration11 : DataMigration<LauncherSettingsData> {
    override suspend fun cleanUp() {
    }

    override suspend fun shouldMigrate(currentData: LauncherSettingsData): Boolean {
        return currentData.schemaVersion < 11
    }

    override suspend fun migrate(currentData: LauncherSettingsData): LauncherSettingsData {
        return currentData.copy(
            schemaVersion = 11,
            dockApps = currentData.dockApps - "toggle://usb_debugging",
        )
    }
}
