package de.mm20.launcher2.ui.launcher.search.command

import android.content.Context
import android.content.Intent
import de.mm20.launcher2.ui.R

/**
 * Finds the screens the device's own Settings app lets other apps open, beyond the hand-written
 * ones. One UI exports a few hundred, most of them unreachable from any documented intent.
 */
internal object SettingsDiscovery {

    private const val SettingsPackage = "com.android.settings"
    private const val MaxDiscovered = 160

    private val camelBreaks = Regex("(?<=[a-z0-9])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])|[_$]+")
    private val noise = setOf("settings", "activity", "sub", "dashboard", "fragment", "main", "top", "level")

    /** Must be called off the main thread: it loads a label per screen. */
    fun discover(context: Context, known: List<SystemSettingEntry>): List<SystemSettingEntry> {
        return try {
            val pm = context.packageManager
            val appLabel = runCatching {
                pm.getApplicationLabel(pm.getApplicationInfo(SettingsPackage, 0)).toString()
            }.getOrNull()

            val taken = HashSet<String>()
            known.forEach { entry ->
                taken += normalize(entry.title)
                entry.aliases.forEach { taken += normalize(it) }
            }
            val knownComponents = known.mapNotNullTo(HashSet()) { it.component?.second }

            // Asking for the activities by intent keeps the reply small. Asking for the package's
            // whole activity list can overflow the binder transaction on One UI.
            val activities = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).setPackage(SettingsPackage), 0)

            val found = ArrayList<SystemSettingEntry>()
            for (resolved in activities) {
                if (found.size >= MaxDiscovered) break
                val info = resolved.activityInfo ?: continue
                if (!info.exported || !info.isEnabled || info.permission != null) continue
                if (info.name in knownComponents) continue

                val label = resolved.loadLabel(pm).toString().trim()
                if (label.length < 3 || label == appLabel || label.contains(info.packageName)) continue
                if (!taken.add(normalize(label))) continue

                val words = wordsOf(info.name)
                found += SystemSettingEntry(
                    id = "discovered:${info.name}",
                    title = label,
                    category = appLabel ?: "Settings",
                    subtitle = words.joinToString(" ").ifBlank { label },
                    aliases = listOfNotNull(words.joinToString(" ").takeIf { it.isNotBlank() }),
                    actions = emptyList(),
                    iconRes = R.drawable.settings_24px,
                    component = info.packageName to info.name,
                )
            }
            found.sortedBy { it.title.lowercase() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** `com.android.settings.Settings$HighRefreshRatesSettingsActivity` → High, Refresh, Rates. */
    internal fun wordsOf(className: String): List<String> {
        return className.substringAfterLast('.').substringAfterLast('$')
            .split(camelBreaks)
            .filter { it.isNotBlank() && it.lowercase() !in noise }
    }

    private fun normalize(text: String): String =
        text.lowercase().filter { it.isLetterOrDigit() }
}
