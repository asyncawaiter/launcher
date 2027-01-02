package de.mm20.launcher2.preferences.migrations

import androidx.datastore.core.DataMigration
import de.mm20.launcher2.preferences.LauncherSettingsData

/** Adds banking mode to an existing dock once. It replaces the USB debugging switch, now gone. */
internal class Migration12 : DataMigration<LauncherSettingsData> {
    override suspend fun cleanUp() {
    }

    override suspend fun shouldMigrate(currentData: LauncherSettingsData): Boolean {
        return currentData.schemaVersion < 12
    }

    override suspend fun migrate(currentData: LauncherSettingsData): LauncherSettingsData {
        return currentData.copy(
            schemaVersion = 12,
            dockApps = if (currentData.dockApps.isEmpty()) {
                currentData.dockApps
            } else {
                (currentData.dockApps - "toggle://usb_debugging" + "toggle://banking_mode").distinct()
            },
        )
    }
}
