package de.mm20.launcher2.ui.launcher.search.command

import android.content.Context
import android.provider.Settings
import androidx.core.content.edit

/**
 * Turns everything off that banking apps refuse to open with, and later turns back on what was on
 * before. Only the switches themselves are written. The Settings app is what resets the other
 * developer settings, when its own switch is used.
 */
internal class BankingMode(private val phone: Phone) {

    interface Phone {
        fun isOn(setting: String): Boolean
        fun write(setting: String, on: Boolean)

        /** What to turn back on, or null while banking mode was not used. Survives a restart. */
        var remembered: Set<String>?
    }

    /** False as soon as any of them is on again, whoever did it: a banking app would complain. */
    val isOn: Boolean
        get() = phone.remembered != null && Blocked.none { phone.isOn(it) }

    fun set(on: Boolean) {
        if (on) {
            // Saved before anything is turned off, and added to what an unfinished round left off
            phone.remembered = phone.remembered.orEmpty() + Blocked.filter { phone.isOn(it) }
            Blocked.reversed().forEach { if (phone.isOn(it)) phone.write(it, false) }
        } else {
            val remembered = phone.remembered ?: return
            Blocked.forEach { if (it in remembered) phone.write(it, true) }
            phone.remembered = null
        }
    }

    companion object {
        /** In the order they are turned on. Wireless debugging comes last, it needs the others. */
        val Blocked = listOf(
            Settings.Global.DEVELOPMENT_SETTINGS_ENABLED,
            Settings.Global.ADB_ENABLED,
            "adb_wifi_enabled",
        )

        fun of(context: Context) = BankingMode(object : Phone {
            private val resolver = context.contentResolver
            private val prefs = context.getSharedPreferences("banking_mode", Context.MODE_PRIVATE)

            override fun isOn(setting: String) = Settings.Global.getInt(resolver, setting, 0) == 1

            override fun write(setting: String, on: Boolean) {
                Settings.Global.putInt(resolver, setting, if (on) 1 else 0)
            }

            override var remembered: Set<String>?
                get() = prefs.getStringSet("turn_back_on", null)
                set(value) = prefs.edit(commit = true) { putStringSet("turn_back_on", value) }
        })
    }
}
