package de.mm20.launcher2.preferences.migrations

import de.mm20.launcher2.preferences.GestureAction
import de.mm20.launcher2.preferences.LauncherSettingsData
import de.mm20.launcher2.preferences.WidgetScreenTarget
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Migration7Test {

    private val migration = Migration7()

    /** Settings as an install from before the app drawer had its own page would hold them. */
    private fun version6(swipeLeft: GestureAction = GestureAction.NoAction) = LauncherSettingsData().copy(
        schemaVersion = 6,
        gesturesSwipeLeft = swipeLeft,
    )

    // The settings file is written and read with these options.
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        coerceInputValues = true
    }

    @Test
    fun anUnboundSwipeLeftOpensTheAppDrawer() = runBlocking {
        val migrated = migration.migrate(version6())

        assertEquals(GestureAction.AppDrawer, migrated.gesturesSwipeLeft)
    }

    @Test
    fun theSchemaVersionIsBumpedToSeven() = runBlocking {
        assertEquals(7, migration.migrate(version6()).schemaVersion)
        assertEquals(7, migration.migrate(version6(GestureAction.Notifications)).schemaVersion)
    }

    @Test
    fun aSwipeLeftTheUserBoundIsKept() = runBlocking {
        val bound = listOf(
            GestureAction.Search,
            GestureAction.Notifications,
            GestureAction.QuickSettings,
            GestureAction.ScreenLock,
            GestureAction.PowerMenu,
            GestureAction.Recents,
            GestureAction.Feed,
            GestureAction.LauncherSettings,
            GestureAction.Widgets(WidgetScreenTarget.Widgets2),
            GestureAction.Launch("app://com.example/.Main"),
        )
        for (action in bound) {
            assertEquals(action, migration.migrate(version6(action)).gesturesSwipeLeft)
        }
    }

    @Test
    fun nothingElseIsTouched() = runBlocking {
        val before = version6().copy(
            gesturesSwipeDown = GestureAction.Notifications,
            gesturesSwipeUp = GestureAction.Widgets(WidgetScreenTarget.Widgets3),
            gesturesSwipeRight = GestureAction.Feed,
            gesturesDoubleTap = GestureAction.NoAction,
            gesturesLongPress = GestureAction.Search,
            gesturesHomeButton = GestureAction.Recents,
            gridColumnCount = 6,
            favoritesEnabled = false,
        )

        val after = migration.migrate(before)

        assertEquals(
            before.copy(schemaVersion = 7, gesturesSwipeLeft = GestureAction.AppDrawer),
            after,
        )
        // An unbound gesture other than swipe left stays unbound.
        assertEquals(GestureAction.NoAction, after.gesturesDoubleTap)
    }

    @Test
    fun onlySettingsOlderThanSevenAreMigrated() = runBlocking {
        assertTrue(migration.shouldMigrate(version6()))
        assertTrue(migration.shouldMigrate(version6().copy(schemaVersion = 2)))
        assertFalse(migration.shouldMigrate(version6().copy(schemaVersion = 7)))
        // Someone who has since unbound swipe left on purpose keeps it unbound.
        val unboundOnPurpose = version6().copy(schemaVersion = 7)
        assertFalse(migration.shouldMigrate(unboundOnPurpose))
        assertEquals(GestureAction.NoAction, unboundOnPurpose.gesturesSwipeLeft)
    }

    @Test
    fun aNewInstallStartsAtLeastOnVersionSevenWithTheDrawerOnSwipeLeft() {
        val fresh = LauncherSettingsData()

        assertTrue(fresh.schemaVersion >= 7)
        assertEquals(GestureAction.AppDrawer, fresh.gesturesSwipeLeft)
        assertEquals(GestureAction.Search, fresh.gesturesSwipeDown)
        assertEquals(GestureAction.Widgets(), fresh.gesturesSwipeUp)
        assertFalse(runBlocking { migration.shouldMigrate(fresh) })
    }

    @Test
    fun aStoredVersion6FileMigratesAndSurvivesBeingWrittenBack() = runBlocking {
        // What is on disk: every field written out, swipe left unbound, widgets on swipe up.
        val stored = json.encodeToString(
            LauncherSettingsData.serializer(),
            version6().copy(gridColumnCount = 7, gesturesSwipeUp = GestureAction.Widgets(WidgetScreenTarget.Widgets2)),
        )
        assertTrue(stored.contains("\"schemaVersion\":6"))
        assertTrue(stored.contains("\"gesturesSwipeLeft\":{\"type\":\"no_action\"}"))

        val read = json.decodeFromString(LauncherSettingsData.serializer(), stored)
        assertTrue(migration.shouldMigrate(read))
        val written = json.encodeToString(LauncherSettingsData.serializer(), migration.migrate(read))

        assertTrue(written.contains("\"gesturesSwipeLeft\":{\"type\":\"app_drawer\"}"))
        val reread = json.decodeFromString(LauncherSettingsData.serializer(), written)
        assertEquals(7, reread.schemaVersion)
        assertEquals(GestureAction.AppDrawer, reread.gesturesSwipeLeft)
        assertEquals(GestureAction.Widgets(WidgetScreenTarget.Widgets2), reread.gesturesSwipeUp)
        assertEquals(7, reread.gridColumnCount)
        assertFalse(migration.shouldMigrate(reread))
    }
}
