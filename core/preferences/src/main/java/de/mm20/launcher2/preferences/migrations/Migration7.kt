package de.mm20.launcher2.preferences.migrations

import androidx.datastore.core.DataMigration
import de.mm20.launcher2.preferences.GestureAction
import de.mm20.launcher2.preferences.LauncherSettingsData

/**
 * The app drawer moved out of Search onto a page of its own, opened by swiping left on the home
 * screen. Swipe left did nothing by default, so an install that never bound it gets the drawer
 * there. A swipe left that was bound to anything else is the user's choice and is left alone.
 */
class Migration7 : DataMigration<LauncherSettingsData> {
    override suspend fun cleanUp() {
    }

    override suspend fun shouldMigrate(currentData: LauncherSettingsData): Boolean {
        return currentData.schemaVersion < 7
    }

    override suspend fun migrate(currentData: LauncherSettingsData): LauncherSettingsData {
        return currentData.copy(
            schemaVersion = 7,
            gesturesSwipeLeft = if (currentData.gesturesSwipeLeft == GestureAction.NoAction) {
                GestureAction.AppDrawer
            } else {
                currentData.gesturesSwipeLeft
            },
        )
    }
}
