package de.mm20.launcher2.activity

import android.app.Activity
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import de.mm20.launcher2.R
import de.mm20.launcher2.appshortcuts.AppShortcut
import de.mm20.launcher2.preferences.ui.UiSettings
import de.mm20.launcher2.services.favorites.FavoritesService
import org.koin.android.ext.android.inject

class AddItemActivity : Activity() {

    private val favoritesService: FavoritesService by inject()
    private val uiSettings: UiSettings by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val shortcut = AppShortcut(this, intent)
        if (shortcut != null) {
            favoritesService.pinItem(shortcut)
            uiSettings.addToDock(shortcut.key)
            Toast.makeText(this, R.string.shortcut_added_to_home, Toast.LENGTH_SHORT).show()
        } else {
            Log.w("MM20", "Shortcut could not be added")
            Toast.makeText(this, R.string.shortcut_add_failed, Toast.LENGTH_SHORT).show()
        }
        finish()
    }
}
