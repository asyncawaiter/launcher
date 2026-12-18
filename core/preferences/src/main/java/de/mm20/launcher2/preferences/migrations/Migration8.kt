package de.mm20.launcher2.preferences.migrations

import androidx.datastore.core.DataMigration
import de.mm20.launcher2.preferences.LauncherSettingsData

/**
 * Gemini Live and Google Lens now live directly inside the Search command deck, and Google
 * dispatch sits at the trailing edge of the deck row, so the persistent bottom Google search
 * bar is disabled by default (users can still re-enable it from Home Screen or Dock settings).
 */
class Migration8 : DataMigration<LauncherSettingsData> {
    override suspend fun cleanUp() {
    }

    override suspend fun shouldMigrate(currentData: LauncherSettingsData): Boolean {
        return currentData.schemaVersion < 8
    }

    override suspend fun migrate(currentData: LauncherSettingsData): LauncherSettingsData {
        return currentData.copy(
            schemaVersion = 8,
            homeScreenGoogleBar = false,
        )
    }
}
