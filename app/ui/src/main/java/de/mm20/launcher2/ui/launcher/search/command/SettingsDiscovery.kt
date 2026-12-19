package de.mm20.launcher2.ui.launcher.search.command

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.os.Build
import android.os.UserManager
import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.core.content.getSystemService
import de.mm20.launcher2.ui.R
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.util.Locale

/**
 * Discovers deep, granular Settings rows on the device beyond the hand-curated entries in
 * [SystemSettingsIndex]:
 *
 * 1. **Exported activities** in `com.android.settings` (with `FRAGMENT_CLASS` metadata so child
 *    fragments resolve to their exact exported sub-activity where available).
 * 2. **Compiled preference XML screens** inside `com.android.settings` (both Samsung One UI
 *    `sec_*.xml` screens and AOSP fallback XMLs), read via the public
 *    [PackageManager.getResourcesForApplication] API. Every preference row with a clean title and
 *    key is indexed with `highlightKey = android:key` so Settings opens the exact screen and
 *    auto-scrolls/highlights that row.
 * 3. **On-disk JSON cache** stamped by `com.android.settings` versionCode + locale so subsequent
 *    launcher starts load in a few milliseconds without re-parsing XMLs.
 */
internal object SettingsDiscovery {

    private const val SettingsPackage = "com.android.settings"
    private const val FragmentClassMeta = "com.android.settings.FRAGMENT_CLASS"
    private const val AndroidNs = "http://schemas.android.com/apk/res/android"
    private const val AppNs = "http://schemas.android.com/apk/res-auto"

    private const val MaxDiscoveredActivities = 500
    private const val MaxXmlEntries = 2400
    private const val CacheFileName = "settings_deep_index_v1.json"
    private const val CacheSchemaVersion = 1

    private val camelBreaks = Regex("(?<=[a-z0-9])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])|[_$]+")
    private val noise = setOf("settings", "activity", "sub", "dashboard", "fragment", "main", "top", "level", "sec")
    private val placeholderFormat = Regex("%[0-9$]*[sdif]|\\{[0-9]+\\}")
    private val junkTitles = setOf("placeholder", "dummy", "test", "title", "summary", "header", "divider", "space")

    private data class ScreenSpec(
        val xmlName: String,
        val screenTitle: String,
        val actions: List<String>,
        @DrawableRes val iconRes: Int,
        val fallbackFragment: String? = null,
    )

    /**
     * Core One UI (`sec_*`, `as_*`) and AOSP preference XML screens mapped to their launch actions
     * (deepest screen first). Missing XMLs on a given OEM/OS version are skipped silently.
     */
    private val xmlScreens: List<ScreenSpec> = listOf(
        // Developer options (Window / Transition / Animator scales, DPI, USB, Wireless ADB, etc.)
        ScreenSpec("development_settings", "Developer options", listOf(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS), R.drawable.terminal_24px),
        ScreenSpec("sec_development_settings", "Developer options", listOf(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS), R.drawable.terminal_24px),

        // Display, Dark mode, Eye comfort, Refresh rate, Font, Navigation, Foldable/Cover
        ScreenSpec("sec_display_settings", "Display", listOf(Settings.ACTION_DISPLAY_SETTINGS), R.drawable.light_mode_24px),
        ScreenSpec("display_settings", "Display", listOf(Settings.ACTION_DISPLAY_SETTINGS), R.drawable.light_mode_24px),
        ScreenSpec("sec_display_dark_mode_settings", "Dark mode", listOf("com.samsung.settings.DARK_MODE_SETTINGS", Settings.ACTION_DISPLAY_SETTINGS), R.drawable.dark_mode_24px),
        ScreenSpec("sec_eyecomfort_settings", "Eye comfort shield", listOf("com.samsung.settings.EYE_COMFORT_SETTINGS", Settings.ACTION_NIGHT_DISPLAY_SETTINGS, Settings.ACTION_DISPLAY_SETTINGS), R.drawable.eyeglasses_24px),
        ScreenSpec("sec_high_refresh_rate", "Motion smoothness", listOf("com.samsung.settings.HIGH_REFRESH_RATE_SETTINGS", Settings.ACTION_DISPLAY_SETTINGS), R.drawable.light_mode_24px),
        ScreenSpec("sec_font_size", "Font size and style", listOf("com.samsung.settings.FONT_SIZE_SETTINGS", Settings.ACTION_DISPLAY_SETTINGS), R.drawable.light_mode_24px),
        ScreenSpec("sec_cover_screen_orientation_settings", "Cover screen", listOf(Settings.ACTION_DISPLAY_SETTINGS), R.drawable.splitscreen_right_20px),
        ScreenSpec("sec_folding_alert_settings", "Foldable display", listOf(Settings.ACTION_DISPLAY_SETTINGS), R.drawable.splitscreen_right_20px),
        ScreenSpec("fold_lock_behavior_settings", "Continue apps on cover screen", listOf(Settings.ACTION_DISPLAY_SETTINGS), R.drawable.splitscreen_right_20px),
        ScreenSpec("button_navigation_settings", "Navigation bar", listOf("com.samsung.settings.NAVIGATIONBAR_SETTINGS", Settings.ACTION_DISPLAY_SETTINGS), R.drawable.gesture_24px),
        ScreenSpec("gesture_navigation_settings", "Navigation bar", listOf("com.samsung.settings.NAVIGATIONBAR_SETTINGS", Settings.ACTION_DISPLAY_SETTINGS), R.drawable.gesture_24px),

        // Connections, Wi-Fi, Hotspot, Tethering, Bluetooth, NFC, Data usage
        ScreenSpec("sec_connections_settings", "Connections", listOf(Settings.ACTION_WIRELESS_SETTINGS), R.drawable.public_24px),
        ScreenSpec("sec_wireless_settings", "More connection settings", listOf(Settings.ACTION_WIRELESS_SETTINGS), R.drawable.public_24px),
        ScreenSpec("sec_wifi_configure_settings", "Intelligent Wi-Fi", listOf(Settings.ACTION_WIFI_SETTINGS), R.drawable.public_24px),
        ScreenSpec("sec_wifi_connectivity_labs_settings", "Connectivity labs", listOf(Settings.ACTION_WIFI_SETTINGS), R.drawable.public_24px),
        ScreenSpec("sec_wifi_ap_settings", "Mobile Hotspot", listOf("android.settings.WIFI_AP_SETTINGS", "com.samsung.settings.WIFI_AP_SETTINGS", Settings.ACTION_WIRELESS_SETTINGS), R.drawable.public_24px),
        ScreenSpec("sec_tether_prefs", "Mobile Hotspot and Tethering", listOf("android.settings.TETHER_SETTINGS", Settings.ACTION_WIRELESS_SETTINGS), R.drawable.public_24px),
        ScreenSpec("sec_data_usage", "Data usage", listOf("android.settings.DATA_USAGE_SETTINGS", Settings.ACTION_WIRELESS_SETTINGS), R.drawable.public_24px),
        ScreenSpec("sec_nfc_settings", "NFC and contactless payments", listOf(Settings.ACTION_NFC_SETTINGS, Settings.ACTION_WIRELESS_SETTINGS), R.drawable.public_24px),
        ScreenSpec("nfc_and_payment_settings", "NFC and contactless payments", listOf(Settings.ACTION_NFC_SETTINGS, Settings.ACTION_WIRELESS_SETTINGS), R.drawable.public_24px),
        ScreenSpec("sec_bluetooth_advanced_settings", "Bluetooth advanced", listOf(Settings.ACTION_BLUETOOTH_SETTINGS), R.drawable.tune_24px),
        ScreenSpec("sec_bluetooth_more_settings", "Bluetooth", listOf(Settings.ACTION_BLUETOOTH_SETTINGS), R.drawable.tune_24px),
        ScreenSpec("bluetooth_settings", "Bluetooth", listOf(Settings.ACTION_BLUETOOTH_SETTINGS), R.drawable.tune_24px),

        // Connected devices & Continuity
        ScreenSpec("sec_multi_devices", "Connected devices", listOf(Settings.ACTION_WIRELESS_SETTINGS, Settings.ACTION_SETTINGS), R.drawable.open_in_new_24px),
        ScreenSpec("sec_continuity_settings", "Continue apps on other devices", listOf(Settings.ACTION_SETTINGS), R.drawable.open_in_new_24px),

        // Sounds and vibration
        ScreenSpec("as_sound_vibration_settings_v2", "Sounds and vibration", listOf(Settings.ACTION_SOUND_SETTINGS), R.drawable.tune_24px),
        ScreenSpec("as_sound_settings_v2", "Sounds and vibration", listOf(Settings.ACTION_SOUND_SETTINGS), R.drawable.tune_24px),
        ScreenSpec("as_system_sound_settings", "System sound", listOf(Settings.ACTION_SOUND_SETTINGS), R.drawable.tune_24px),
        ScreenSpec("as_volume_settings", "Volume", listOf(Settings.ACTION_SOUND_SETTINGS), R.drawable.tune_24px),

        // Notifications
        ScreenSpec("sec_configure_notification_settings", "Notifications", listOf("android.settings.NOTIFICATION_SETTINGS", Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS), R.drawable.notifications_24px),
        ScreenSpec("sec_configure_notification_more_settings", "Notification advanced", listOf("android.settings.NOTIFICATION_SETTINGS", Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS), R.drawable.notifications_24px),
        ScreenSpec("sec_notification_statusbar_settings", "Status bar", listOf("android.settings.NOTIFICATION_SETTINGS", Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS), R.drawable.notifications_24px),
        ScreenSpec("sec_notification_assist_settings", "Notifications", listOf("android.settings.NOTIFICATION_SETTINGS", Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS), R.drawable.notifications_24px),
        ScreenSpec("sec_lockscreen_notification_settings", "Lock screen notifications", listOf("android.settings.LOCK_SCREEN_SETTINGS", "android.settings.NOTIFICATION_SETTINGS"), R.drawable.notifications_24px),

        // Lock screen, Security, Privacy, Biometrics
        ScreenSpec("sec_lockscreen_settings", "Lock screen", listOf("android.settings.LOCK_SCREEN_SETTINGS", Settings.ACTION_SECURITY_SETTINGS), R.drawable.lock_24px),
        ScreenSpec("sec_secured_lock_settings", "Secure lock settings", listOf("android.settings.LOCK_SCREEN_SETTINGS", Settings.ACTION_SECURITY_SETTINGS), R.drawable.lock_24px),
        ScreenSpec("sec_security_and_privacy_settings", "Security and privacy", listOf(Settings.ACTION_SECURITY_SETTINGS, Settings.ACTION_PRIVACY_SETTINGS), R.drawable.lock_24px),
        ScreenSpec("sec_security_advanced_settings", "More security settings", listOf(Settings.ACTION_SECURITY_SETTINGS), R.drawable.lock_24px),
        ScreenSpec("sec_other_privacy_settings", "More privacy settings", listOf(Settings.ACTION_PRIVACY_SETTINGS, Settings.ACTION_SECURITY_SETTINGS), R.drawable.lock_24px),
        ScreenSpec("sec_security_and_privacy_theft_protection_settings", "Theft protection", listOf(Settings.ACTION_SECURITY_SETTINGS), R.drawable.lock_24px),
        ScreenSpec("sec_biometrics_settings", "Biometrics", listOf(Settings.ACTION_BIOMETRIC_ENROLL, Settings.ACTION_SECURITY_SETTINGS), R.drawable.lock_24px),
        ScreenSpec("sec_fingerprint", "Fingerprints", listOf(Settings.ACTION_BIOMETRIC_ENROLL, Settings.ACTION_SECURITY_SETTINGS), R.drawable.lock_24px),
        ScreenSpec("privacy_settings", "Privacy", listOf(Settings.ACTION_PRIVACY_SETTINGS, Settings.ACTION_SECURITY_SETTINGS), R.drawable.lock_24px),
        ScreenSpec("security_dashboard_settings", "Security", listOf(Settings.ACTION_SECURITY_SETTINGS), R.drawable.lock_24px),

        // Location
        ScreenSpec("sec_location_settings", "Location", listOf(Settings.ACTION_LOCATION_SOURCE_SETTINGS), R.drawable.location_on_24px),

        // Advanced features, Labs, Multi window, Motions & gestures
        ScreenSpec("sec_useful_feature", "Advanced features", listOf("com.samsung.settings.USEFUL_FEATURE_MAIN_SETTINGS", Settings.ACTION_SETTINGS), R.drawable.tune_24px),
        ScreenSpec("sec_useful_feature_labs", "Labs", listOf("com.samsung.settings.USEFUL_FEATURE_MAIN_SETTINGS", Settings.ACTION_SETTINGS), R.drawable.splitscreen_top_20px),
        ScreenSpec("sec_useful_feature_multi_window", "Multi window", listOf("com.samsung.settings.USEFUL_FEATURE_MAIN_SETTINGS", Settings.ACTION_SETTINGS), R.drawable.splitscreen_top_20px),
        ScreenSpec("sec_motion_and_gesture_settings", "Motions and gestures", listOf("com.samsung.settings.USEFUL_FEATURE_MAIN_SETTINGS", Settings.ACTION_SETTINGS), R.drawable.gesture_24px),
        ScreenSpec("sec_smart_popup_view_settings", "Smart pop-up view", listOf("com.samsung.settings.USEFUL_FEATURE_MAIN_SETTINGS", Settings.ACTION_SETTINGS), R.drawable.splitscreen_top_20px),

        // Accessibility
        ScreenSpec("sec_accessibility_settings", "Accessibility", listOf(Settings.ACTION_ACCESSIBILITY_SETTINGS), R.drawable.tune_24px),
        ScreenSpec("accessibility_visibility_enhancements", "Visibility enhancements", listOf(Settings.ACTION_ACCESSIBILITY_SETTINGS), R.drawable.tune_24px),
        ScreenSpec("accessibility_hearing_enhancements", "Hearing enhancements", listOf(Settings.ACTION_ACCESSIBILITY_SETTINGS), R.drawable.tune_24px),
        ScreenSpec("accessibility_interaction_and_dexterity", "Interaction and dexterity", listOf(Settings.ACTION_ACCESSIBILITY_SETTINGS), R.drawable.tune_24px),
        ScreenSpec("accessibility_advanced_settings", "Accessibility advanced", listOf(Settings.ACTION_ACCESSIBILITY_SETTINGS), R.drawable.tune_24px),

        // General management, Date & time, Mouse, Keyboard, Accounts, Reset
        ScreenSpec("sec_general_device_settings", "General management", listOf(Settings.ACTION_LOCALE_SETTINGS, Settings.ACTION_SETTINGS), R.drawable.settings_24px),
        ScreenSpec("sec_date_time_prefs", "Date and time", listOf(Settings.ACTION_DATE_SETTINGS), R.drawable.schedule_24px),
        ScreenSpec("sec_mouse_settings", "Mouse and trackpad", listOf(Settings.ACTION_INPUT_METHOD_SETTINGS, Settings.ACTION_SETTINGS), R.drawable.keyboard_24px),
        ScreenSpec("physical_keyboard_settings", "Physical keyboard", listOf(Settings.ACTION_HARD_KEYBOARD_SETTINGS, Settings.ACTION_INPUT_METHOD_SETTINGS), R.drawable.keyboard_24px),
        ScreenSpec("sec_cloud_account_settings", "Accounts and backup", listOf(Settings.ACTION_SYNC_SETTINGS), R.drawable.person_24px),
        ScreenSpec("sec_reset_dashboard_fragment", "Reset", listOf(Settings.ACTION_PRIVACY_SETTINGS, Settings.ACTION_SETTINGS), R.drawable.settings_backup_restore_24px),

        // External display / DeX, Battery, About phone
        ScreenSpec("sec_external_display", "External display", listOf(Settings.ACTION_DISPLAY_SETTINGS), R.drawable.open_in_new_24px),
        ScreenSpec("sec_dock_settings", "DeX & Dock", listOf("com.android.settings.DOCK_SETTINGS", Settings.ACTION_DISPLAY_SETTINGS), R.drawable.open_in_new_24px),
        ScreenSpec("sec_battery_info_settings", "Battery information", listOf(Intent.ACTION_POWER_USAGE_SUMMARY, Settings.ACTION_DEVICE_INFO_SETTINGS), R.drawable.battery_full_24px),
        ScreenSpec("battery_saver_settings", "Power saving", listOf(Settings.ACTION_BATTERY_SAVER_SETTINGS, Intent.ACTION_POWER_USAGE_SUMMARY), R.drawable.battery_full_24px),
        ScreenSpec("sec_my_device_info", "About phone", listOf(Settings.ACTION_DEVICE_INFO_SETTINGS), R.drawable.info_24px),
        ScreenSpec("sec_software_info_settings", "Software information", listOf(Settings.ACTION_DEVICE_INFO_SETTINGS), R.drawable.info_24px),
    )

    /** Must be called off the main thread: reads activities and compiled Settings XMLs (cached). */
    fun discover(context: Context, known: List<SystemSettingEntry>): List<SystemSettingEntry> {
        return try {
            val pm = context.packageManager
            val stamp = cacheStamp(pm)
            readCache(context, stamp)?.let { return it }

            val appLabel = runCatching {
                pm.getApplicationLabel(pm.getApplicationInfo(SettingsPackage, 0)).toString()
            }.getOrNull()

            // Deduplicate against hand-written titles and highlightKeys (NOT aliases, so granular
            // rows like "Transition animation scale" aren't blocked by a broader alias).
            val takenTitles = HashSet<String>()
            val takenKeys = HashSet<String>()
            known.forEach { entry ->
                takenTitles += normalize(entry.title)
                entry.highlightKey?.let { takenKeys += it }
            }
            val knownComponents = known.mapNotNullTo(HashSet()) { it.component?.second }

            // 1. Exported Settings activities + fragment-to-activity mapping.
            val activities = querySettingsActivities(pm)
            val fragmentToActivity = HashMap<String, Pair<String, String>>()
            val discoveredActivities = ArrayList<SystemSettingEntry>()

            for (resolved in activities) {
                val info = resolved.activityInfo ?: continue
                if (!info.exported || !info.isEnabled || info.permission != null) continue

                val fragmentClass = info.metaData?.getString(FragmentClassMeta)
                if (!fragmentClass.isNullOrBlank()) {
                    fragmentToActivity.putIfAbsent(fragmentClass, info.packageName to info.name)
                }

                if (discoveredActivities.size >= MaxDiscoveredActivities) continue
                if (info.name in knownComponents) continue

                val label = resolved.loadLabel(pm).toString().trim()
                if (!isUsableSettingTitle(label, appLabel, info.packageName)) continue
                if (!takenTitles.add(normalize(label))) continue

                val words = wordsOf(info.name)
                discoveredActivities += SystemSettingEntry(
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

            // 2. Deep preference rows from com.android.settings compiled XMLs.
            val xmlEntries = discoverFromXml(
                pm = pm,
                appLabel = appLabel,
                takenTitles = takenTitles,
                takenKeys = takenKeys,
                fragmentToActivity = fragmentToActivity,
            )

            val combined = (discoveredActivities + xmlEntries).sortedBy { it.title.lowercase() }
            writeCache(context, stamp, combined)
            combined
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun querySettingsActivities(pm: PackageManager): List<android.content.pm.ResolveInfo> {
        val intent = Intent(Intent.ACTION_MAIN).setPackage(SettingsPackage)
        return runCatching {
            pm.queryIntentActivities(intent, PackageManager.GET_META_DATA)
        }.getOrElse {
            runCatching { pm.queryIntentActivities(intent, 0) }.getOrDefault(emptyList())
        }
    }

    private fun discoverFromXml(
        pm: PackageManager,
        appLabel: String?,
        takenTitles: MutableSet<String>,
        takenKeys: MutableSet<String>,
        fragmentToActivity: Map<String, Pair<String, String>>,
    ): List<SystemSettingEntry> {
        val settingsRes = runCatching { pm.getResourcesForApplication(SettingsPackage) }.getOrNull()
            ?: return emptyList()

        val found = ArrayList<SystemSettingEntry>()
        for (spec in xmlScreens) {
            if (found.size >= MaxXmlEntries) break
            val resId = settingsRes.getIdentifier(spec.xmlName, "xml", SettingsPackage)
            if (resId == 0) continue

            val parsed = parsePreferenceXml(settingsRes, resId)
            for (pref in parsed) {
                if (found.size >= MaxXmlEntries) break
                if (!isUsableSettingTitle(pref.title, appLabel, SettingsPackage)) continue
                val key = pref.key?.takeIf { it.isNotBlank() }
                val directComponent = pref.fragment?.let { fragmentToActivity[it] }
                val intentAction = pref.intentAction?.takeIf {
                    Intent(it).resolveActivity(pm) != null
                }
                if (key == null && directComponent == null && intentAction == null) continue
                if (key != null && !takenKeys.add(key)) continue
                if (!takenTitles.add(normalize(pref.title))) continue

                val keyWords = key?.let { wordsOf(it).joinToString(" ") }.orEmpty()
                val categoryLabel = pref.category?.takeIf { it.isNotBlank() }
                val subtitle = pref.summary
                    ?: categoryLabel
                    ?: spec.screenTitle
                val aliases = buildList {
                    if (keyWords.isNotBlank()) add(keyWords)
                    if (!categoryLabel.isNullOrBlank()) add(categoryLabel)
                    addAll(pref.keywords)
                    pref.summary?.let { add(it) }
                }.distinct()

                val actions = buildList {
                    if (intentAction != null) add(intentAction)
                    addAll(spec.actions)
                }.distinct()

                found += SystemSettingEntry(
                    id = "xml:${spec.xmlName}:${key ?: normalize(pref.title)}",
                    title = pref.title,
                    category = spec.screenTitle,
                    subtitle = subtitle,
                    aliases = aliases,
                    actions = actions,
                    iconRes = spec.iconRes,
                    component = directComponent,
                    highlightKey = key,
                    within = if (directComponent == null && intentAction == null) spec.screenTitle else null,
                )
            }
        }
        return found
    }

    private data class ParsedPref(
        val key: String?,
        val title: String,
        val summary: String?,
        val category: String?,
        val fragment: String?,
        val keywords: List<String>,
        var intentAction: String? = null,
    )

    private fun parsePreferenceXml(res: Resources, resId: Int): List<ParsedPref> {
        val result = ArrayList<ParsedPref>()
        try {
            res.getXml(resId).use { parser ->
                var currentCategory: String? = null
                var categoryDepth = -1
                var currentPref: ParsedPref? = null
                var prefDepth = -1

                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    when (event) {
                        XmlPullParser.START_TAG -> {
                            val tag = parser.name.orEmpty()
                            val simpleTag = tag.substringAfterLast('.')
                            val depth = parser.depth

                            when {
                                simpleTag.equals("intent", ignoreCase = true) -> {
                                    if (currentPref != null && depth == prefDepth + 1) {
                                        val action = resolveAttrString(res, parser, AndroidNs, "action")
                                        if (!action.isNullOrBlank() && currentPref.intentAction == null) {
                                            currentPref.intentAction = action
                                        }
                                    }
                                }

                                simpleTag.contains("Category", ignoreCase = true) -> {
                                    val catTitle = resolveAttrString(res, parser, AndroidNs, "title")
                                        ?.let(::cleanLabel)
                                    if (!catTitle.isNullOrBlank() && isUsableSettingTitle(catTitle, null, SettingsPackage)) {
                                        currentCategory = catTitle
                                        categoryDepth = depth
                                    }
                                }

                                !simpleTag.contains("PreferenceScreen", ignoreCase = true) -> {
                                    val title = resolveAttrString(res, parser, AndroidNs, "title")
                                        ?.let(::cleanLabel)
                                    if (!title.isNullOrBlank()) {
                                        val key = resolveAttrString(res, parser, AndroidNs, "key")
                                            ?: resolveAttrString(res, parser, AppNs, "key")
                                        val summary = resolveAttrString(res, parser, AndroidNs, "summary")
                                            ?.let(::cleanSummary)
                                        val fragment = resolveAttrString(res, parser, AndroidNs, "fragment")
                                            ?: resolveAttrString(res, parser, AppNs, "fragment")
                                        val rawKeywords = resolveAttrString(res, parser, AppNs, "keywords")
                                            ?: resolveAttrString(res, parser, AndroidNs, "keywords")
                                        val pref = ParsedPref(
                                            key = key,
                                            title = title,
                                            summary = summary,
                                            category = currentCategory,
                                            fragment = fragment,
                                            keywords = extractKeywords(rawKeywords),
                                        )
                                        result += pref
                                        currentPref = pref
                                        prefDepth = depth
                                    }
                                }
                            }
                        }

                        XmlPullParser.END_TAG -> {
                            val depth = parser.depth
                            if (depth == categoryDepth) {
                                currentCategory = null
                                categoryDepth = -1
                            }
                            if (depth == prefDepth) {
                                currentPref = null
                                prefDepth = -1
                            }
                        }
                    }
                    event = parser.next()
                }
            }
        } catch (_: Exception) {
            // Skip malformed or OEM-private XMLs cleanly.
        }
        return result
    }

    private fun resolveAttrString(
        res: Resources,
        parser: XmlPullParser,
        namespace: String,
        name: String,
    ): String? {
        val resId = (parser as? android.content.res.XmlResourceParser)
            ?.getAttributeResourceValue(namespace, name, 0) ?: 0
        if (resId != 0) {
            return runCatching { res.getString(resId) }.getOrNull()
        }
        val raw = parser.getAttributeValue(namespace, name) ?: return null
        if (raw.startsWith("@")) {
            val parsedId = raw.substring(1).toIntOrNull() ?: return null
            return runCatching { res.getString(parsedId) }.getOrNull()
        }
        return raw
    }

    /** `com.android.settings.Settings$HighRefreshRatesSettingsActivity` → High, Refresh, Rates. */
    internal fun wordsOf(className: String): List<String> {
        return className.substringAfterLast('.').substringAfterLast('$')
            .split(camelBreaks)
            .filter { it.isNotBlank() && it.lowercase() !in noise }
    }

    internal fun cleanLabel(raw: String): String =
        raw.replace('\n', ' ').replace('\r', ' ').replace(Regex("\\s+"), " ").trim()

    internal fun cleanSummary(raw: String): String? {
        val cleaned = cleanLabel(raw)
        if (cleaned.length < 3 || cleaned.length > 96) return null
        if (placeholderFormat.containsMatchIn(cleaned)) return null
        if (cleaned.lowercase() in junkTitles) return null
        return cleaned
    }

    internal fun extractKeywords(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(',', ';', '\n')
            .map(::cleanLabel)
            .filter { it.length >= 2 && it.length <= 48 && !placeholderFormat.containsMatchIn(it) }
            .distinct()
            .take(12)
    }

    internal fun isUsableSettingTitle(title: String, appLabel: String?, packageName: String): Boolean {
        val t = cleanLabel(title)
        if (t.length < 3 || t.length > 72) return false
        if (appLabel != null && t.equals(appLabel, ignoreCase = true)) return false
        if (t.contains(packageName)) return false
        if (placeholderFormat.containsMatchIn(t)) return false
        if (t.lowercase() in junkTitles) return false
        if (t.none { it.isLetter() }) return false
        return true
    }

    private fun normalize(text: String): String =
        text.lowercase().filter { it.isLetterOrDigit() }

    // ─── On-disk cache (Direct-Boot safe, invalidated on Settings update or locale change) ───

    private fun cacheStamp(pm: PackageManager): String {
        val version = runCatching {
            val info = pm.getPackageInfo(SettingsPackage, 0)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
        }.getOrDefault(0L)
        return "$CacheSchemaVersion:$version:${Locale.getDefault().toLanguageTag()}"
    }

    private fun cacheFile(context: Context): File? {
        if (context.getSystemService<UserManager>()?.isUserUnlocked == false) return null
        return File(context.filesDir, CacheFileName)
    }

    private fun readCache(context: Context, expectedStamp: String): List<SystemSettingEntry>? {
        val file = cacheFile(context) ?: return null
        if (!file.isFile) return null
        return try {
            val root = JSONObject(file.readText())
            if (root.optString("stamp") != expectedStamp) return null
            val arr = root.optJSONArray("entries") ?: return null
            val list = ArrayList<SystemSettingEntry>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val compPkg = obj.optString("compPkg").takeIf { it.isNotEmpty() }
                val compCls = obj.optString("compCls").takeIf { it.isNotEmpty() }
                list += SystemSettingEntry(
                    id = obj.getString("id"),
                    title = obj.getString("title"),
                    category = obj.getString("category"),
                    subtitle = obj.optString("subtitle"),
                    aliases = obj.optJSONArray("aliases").toStringList(),
                    actions = obj.optJSONArray("actions").toStringList(),
                    iconRes = iconForKey(obj.optString("icon")),
                    component = if (compPkg != null && compCls != null) compPkg to compCls else null,
                    highlightKey = obj.optString("highlightKey").takeIf { it.isNotEmpty() },
                    within = obj.optString("within").takeIf { it.isNotEmpty() },
                )
            }
            list
        } catch (_: Exception) {
            null
        }
    }

    private fun writeCache(context: Context, stamp: String, entries: List<SystemSettingEntry>) {
        val file = cacheFile(context) ?: return
        try {
            val arr = JSONArray()
            for (entry in entries) {
                arr.put(
                    JSONObject().apply {
                        put("id", entry.id)
                        put("title", entry.title)
                        put("category", entry.category)
                        put("subtitle", entry.subtitle)
                        if (entry.aliases.isNotEmpty()) put("aliases", JSONArray(entry.aliases))
                        if (entry.actions.isNotEmpty()) put("actions", JSONArray(entry.actions))
                        put("icon", iconKey(entry.iconRes))
                        entry.component?.let { (pkg, cls) ->
                            put("compPkg", pkg)
                            put("compCls", cls)
                        }
                        entry.highlightKey?.let { put("highlightKey", it) }
                        entry.within?.let { put("within", it) }
                    }
                )
            }
            val payload = JSONObject().apply {
                put("stamp", stamp)
                put("entries", arr)
            }
            val tmp = File(file.parentFile, "$CacheFileName.tmp")
            tmp.writeText(payload.toString())
            if (!tmp.renameTo(file)) {
                file.writeText(payload.toString())
                tmp.delete()
            }
        } catch (_: Exception) {
            // Cache write is best-effort.
        }
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return List(length()) { optString(it) }.filter { it.isNotEmpty() }
    }

    // Store stable string keys rather than R.drawable integer IDs, which can change across builds.
    private fun iconKey(@DrawableRes res: Int): String = when (res) {
        R.drawable.terminal_24px -> "terminal"
        R.drawable.light_mode_24px -> "light"
        R.drawable.dark_mode_24px -> "dark"
        R.drawable.eyeglasses_24px -> "eye"
        R.drawable.splitscreen_right_20px -> "fold"
        R.drawable.splitscreen_top_20px -> "multi"
        R.drawable.gesture_24px -> "gesture"
        R.drawable.public_24px -> "net"
        R.drawable.open_in_new_24px -> "ext"
        R.drawable.tune_24px -> "tune"
        R.drawable.notifications_24px -> "notif"
        R.drawable.lock_24px -> "lock"
        R.drawable.location_on_24px -> "loc"
        R.drawable.schedule_24px -> "time"
        R.drawable.keyboard_24px -> "kbd"
        R.drawable.person_24px -> "person"
        R.drawable.settings_backup_restore_24px -> "reset"
        R.drawable.battery_full_24px -> "battery"
        R.drawable.info_24px -> "info"
        else -> "settings"
    }

    @DrawableRes
    private fun iconForKey(key: String): Int = when (key) {
        "terminal" -> R.drawable.terminal_24px
        "light" -> R.drawable.light_mode_24px
        "dark" -> R.drawable.dark_mode_24px
        "eye" -> R.drawable.eyeglasses_24px
        "fold" -> R.drawable.splitscreen_right_20px
        "multi" -> R.drawable.splitscreen_top_20px
        "gesture" -> R.drawable.gesture_24px
        "net" -> R.drawable.public_24px
        "ext" -> R.drawable.open_in_new_24px
        "tune" -> R.drawable.tune_24px
        "notif" -> R.drawable.notifications_24px
        "lock" -> R.drawable.lock_24px
        "loc" -> R.drawable.location_on_24px
        "time" -> R.drawable.schedule_24px
        "kbd" -> R.drawable.keyboard_24px
        "person" -> R.drawable.person_24px
        "reset" -> R.drawable.settings_backup_restore_24px
        "battery" -> R.drawable.battery_full_24px
        "info" -> R.drawable.info_24px
        else -> R.drawable.settings_24px
    }
}
