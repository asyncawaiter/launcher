package de.mm20.launcher2.preferences.migrations

import androidx.datastore.core.DataMigration
import de.mm20.launcher2.preferences.LauncherSettingsData

/** Puts the debugging switches in an existing dock once. They can be removed like any icon. */
internal class Migration10 : DataMigration<LauncherSettingsData> {
    override suspend fun cleanUp() {
    }

    override suspend fun shouldMigrate(currentData: LauncherSettingsData): Boolean {
        return currentData.schemaVersion < 10
    }

    override suspend fun migrate(currentData: LauncherSettingsData): LauncherSettingsData {
        return currentData.copy(
            schemaVersion = 10,
            dockApps = if (currentData.dockApps.isEmpty()) {
                currentData.dockApps
            } else {
                (currentData.dockApps + listOf("toggle://wireless_debugging", "toggle://usb_debugging")).distinct()
            },
        )
    }
}
