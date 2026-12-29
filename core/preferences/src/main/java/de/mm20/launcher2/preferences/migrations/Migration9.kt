package de.mm20.launcher2.preferences.migrations

import android.content.Context
import android.content.pm.LauncherApps
import android.os.Process
import android.util.Log
import androidx.core.content.getSystemService
import androidx.datastore.core.DataMigration
import de.mm20.launcher2.preferences.LauncherSettingsData

/**
 * Shortcuts that apps added to the home screen used to be accepted without showing up in the dock.
 * Apps such as Contacts refuse to add them a second time, so put them there now.
 */
internal class Migration9(private val context: Context) : DataMigration<LauncherSettingsData> {
    override suspend fun cleanUp() {
    }

    override suspend fun shouldMigrate(currentData: LauncherSettingsData): Boolean {
        return currentData.schemaVersion < 9
    }

    override suspend fun migrate(currentData: LauncherSettingsData): LauncherSettingsData {
        return currentData.copy(
            schemaVersion = 9,
            dockApps = (currentData.dockApps + pinnedShortcutKeys()).distinct(),
        )
    }

    // shortcut: main profile only, extend if shortcuts of cloned or work apps were lost too
    private fun pinnedShortcutKeys(): List<String> = try {
        context.getSystemService<LauncherApps>()!!.getShortcuts(
            LauncherApps.ShortcutQuery().setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED),
            Process.myUserHandle(),
        ).orEmpty().map { "shortcut://${it.`package`}/${it.id}" }
    } catch (e: Exception) {
        // Not the default launcher, or the profile is locked. Never fail loading the settings.
        Log.w("MM20", "Could not look up pinned shortcuts", e)
        emptyList()
    }
}
