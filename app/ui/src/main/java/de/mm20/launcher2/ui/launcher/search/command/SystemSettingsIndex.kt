package de.mm20.launcher2.ui.launcher.search.command

import android.app.SearchManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.annotation.DrawableRes
import de.mm20.launcher2.ktx.tryStartActivity
import de.mm20.launcher2.ui.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * A screen or a single row of Android Settings.
 *
 * @param actions intent actions that open it, deepest screen first. Later actions are parent
 * screens, used when the device does not have the deeper one.
 * @param component an exported activity that opens it directly, tried before [actions].
 * @param within set when the entry is a row inside a screen and there is no way to open the row
 * itself: the name of the screen that opens instead.
 * @param highlightKey the row's preference key. Settings highlights it on some devices; nothing
 * in the UI promises that it will.
 * @param toggle the switch this entry stands for, if Search can flip it without leaving.
 * @param packageName set when the entry is a page of one app's settings.
 */
data class SystemSettingEntry(
    val id: String,
    val title: String,
    val category: String,
    val subtitle: String,
    val aliases: List<String>,
    val actions: List<String>,
    @DrawableRes val iconRes: Int,
    val component: Pair<String, String>? = null,
    val highlightKey: String? = null,
    val quickPin: Boolean = false,
    val within: String? = null,
    val toggle: SystemToggle? = null,
    val packageName: String? = null,
    val searchQuery: String? = null,
) {
    /** Opens the screen. Returns false if the device has nothing to open for it. */
    fun launch(context: Context): Boolean {
        val target = SystemSettingsIndex.resolve(context, this).intent
        if (target != null && context.tryStartActivity(Intent(target))) return true
        if (actions.isEmpty() && component == null) return false
        return context.tryStartActivity(
            Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    /**
     * What tapping the entry does: flips its switch if that is possible right now, and otherwise
     * opens its screen.
     */
    fun run(context: Context) {
        val toggle = toggle
        if (toggle != null && SystemToggleEngine.flip(context, toggle) != null) return
        if (!launch(context) && toggle != null) {
            (SystemToggleEngine.status(context, toggle) as? ToggleStatus.NeedsAccess)
                ?.let { context.tryStartActivity(it.grant) }
        }
    }

    internal fun candidateIntents(): List<Intent> {
        fun Intent.withExtras(): Intent {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            if (highlightKey != null) {
                putExtra(":settings:fragment_args_key", highlightKey)
                putExtra(
                    ":settings:show_fragment_args",
                    Bundle().apply { putString(":settings:fragment_args_key", highlightKey) },
                )
            }
            if (packageName != null) {
                putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                if (action == Settings.ACTION_APPLICATION_DETAILS_SETTINGS) {
                    data = Uri.fromParts("package", packageName, null)
                }
            }
            if (searchQuery != null) {
                putExtra("query", searchQuery)
                putExtra(SearchManager.QUERY, searchQuery)
            }
            return this
        }
        return buildList {
            component?.let { (pkg, cls) ->
                add(Intent(Intent.ACTION_MAIN).setComponent(ComponentName(pkg, cls)).withExtras())
            }
            actions.forEach { add(Intent(it).withExtras()) }
        }
    }
}

/**
 * Where a [SystemSettingEntry] really leads on this device.
 *
 * @param intent null if nothing on the device opens it.
 * @param exact false if only a parent screen could be found.
 */
data class SettingResolution(
    val intent: Intent?,
    val exact: Boolean,
)

object SystemSettingsIndex {
    val entries: List<SystemSettingEntry> = listOf(
        // ─── Connectivity (direct deep sub-screens) ───────────────────────────
        SystemSettingEntry(
            id = "wifi",
            title = "Wi-Fi",
            category = "Connections",
            subtitle = "Connect & manage Wi-Fi networks",
            aliases = listOf("wifi", "wlan", "internet", "network"),
            actions = listOf(Settings.Panel.ACTION_INTERNET_CONNECTIVITY, Settings.ACTION_WIFI_SETTINGS),
            iconRes = R.drawable.public_24px,
            quickPin = true,
        ),
        SystemSettingEntry(
            id = "wifi_saved",
            title = "Saved Wi-Fi Networks",
            category = "Connections · Wi-Fi",
            subtitle = "Saved networks & QR passwords",
            aliases = listOf("saved wifi", "wifi password", "known networks", "saved networks"),
            actions = listOf("android.settings.WIFI_SAVED_NETWORK_SETTINGS", Settings.ACTION_WIFI_SETTINGS),
            iconRes = R.drawable.public_24px,
        ),
        SystemSettingEntry(
            id = "hotspot",
            title = "Mobile Hotspot",
            category = "Connections · Hotspot",
            subtitle = "Hotspot toggle, password & connected devices",
            aliases = listOf("hotspot", "mobile hotspot", "wifi ap", "ap", "share wifi"),
            actions = listOf(
                "android.settings.WIFI_AP_SETTINGS",
                "com.samsung.settings.WIFI_AP_SETTINGS",
                "android.settings.TETHER_SETTINGS",
                Settings.ACTION_WIRELESS_SETTINGS,
            ),
            iconRes = R.drawable.public_24px,
            quickPin = true,
        ),
        SystemSettingEntry(
            id = "tethering",
            title = "Tethering (USB & Bluetooth)",
            category = "Connections · Hotspot",
            subtitle = "USB, Bluetooth & Ethernet tethering",
            aliases = listOf("tether", "tethering", "usb tether", "bluetooth tether"),
            actions = listOf("android.settings.TETHER_SETTINGS", Settings.ACTION_WIRELESS_SETTINGS),
            iconRes = R.drawable.public_24px,
        ),
        SystemSettingEntry(
            id = "private_dns",
            title = "Private DNS",
            category = "Connections · More",
            subtitle = "Encrypted DNS provider",
            aliases = listOf("dns", "private dns", "adguard", "cloudflare", "nextdns"),
            actions = listOf(Settings.ACTION_WIRELESS_SETTINGS),
            highlightKey = "private_dns_settings",
            within = "Network settings",
            iconRes = R.drawable.lock_24px,
            toggle = SystemToggle.PrivateDns,
        ),
        SystemSettingEntry(
            id = "bluetooth",
            title = "Bluetooth",
            category = "Connections",
            subtitle = "Paired earbuds, watches & audio devices",
            aliases = listOf("bt", "bluetooth", "buds", "headphones", "earbuds", "pair"),
            actions = listOf(Settings.ACTION_BLUETOOTH_SETTINGS),
            iconRes = R.drawable.tune_24px,
            quickPin = true,
        ),
        SystemSettingEntry(
            id = "vpn",
            title = "VPN",
            category = "Connections · More",
            subtitle = "Tailscale, WireGuard & VPN profiles",
            aliases = listOf("vpn", "tailscale", "wireguard", "tunnel"),
            actions = listOf(Settings.ACTION_VPN_SETTINGS),
            iconRes = R.drawable.lock_24px,
            quickPin = true,
        ),
        SystemSettingEntry(
            id = "nfc",
            title = "NFC & Contactless",
            category = "Connections",
            subtitle = "Tap to pay & NFC toggle",
            aliases = listOf("nfc", "wallet", "tap to pay", "contactless", "google pay"),
            actions = listOf(Settings.ACTION_NFC_SETTINGS),
            iconRes = R.drawable.tune_24px,
        ),
        SystemSettingEntry(
            id = "wifi_calling",
            title = "Wi-Fi Calling",
            category = "Connections · SIM",
            subtitle = "Voice calls over Wi-Fi",
            aliases = listOf("wifi calling", "vowifi", "calling"),
            actions = listOf("android.settings.WIFI_CALLING_SETTINGS", Settings.ACTION_WIRELESS_SETTINGS),
            iconRes = R.drawable.call_24px,
        ),
        SystemSettingEntry(
            id = "wifi_direct",
            title = "Wi-Fi Direct",
            category = "Connections · Wi-Fi",
            subtitle = "Direct peer-to-peer Wi-Fi transfer",
            aliases = listOf("wifi direct", "p2p"),
            actions = listOf("com.samsung.settings.WIFI_DIRECT_SETTINGS", Settings.ACTION_WIFI_SETTINGS),
            iconRes = R.drawable.public_24px,
        ),
        SystemSettingEntry(
            id = "data_saver",
            title = "Data Saver",
            category = "Connections · Data",
            subtitle = "Restrict background mobile data",
            aliases = listOf("data saver", "background data", "mobile data"),
            actions = listOf("android.settings.DATA_SAVER_SETTINGS", Settings.ACTION_DATA_USAGE_SETTINGS),
            iconRes = R.drawable.tune_24px,
        ),
        SystemSettingEntry(
            id = "airplane",
            title = "Airplane Mode & Connections",
            category = "Connections",
            subtitle = "Flight mode, mobile network & SIM",
            aliases = listOf("airplane", "flight mode", "sim", "esim", "roaming", "5g"),
            actions = listOf(Settings.ACTION_AIRPLANE_MODE_SETTINGS),
            iconRes = R.drawable.flight_24px,
        ),
        SystemSettingEntry(
            id = "internet_panel",
            title = "Internet Quick Panel",
            category = "Quick Panel",
            subtitle = "Inline Wi-Fi & mobile data switcher",
            aliases = listOf("internet panel", "quick wifi", "switch wifi"),
            actions = listOf("android.settings.panel.action.INTERNET_CONNECTIVITY", Settings.ACTION_WIFI_SETTINGS),
            iconRes = R.drawable.public_24px,
        ),

        // ─── Foldable & One UI Deep Controls ──────────────────────────────────
        SystemSettingEntry(
            id = "labs",
            title = "Labs (Foldable Features)",
            category = "Foldable · Advanced",
            subtitle = "Multi-window for all apps, landscape & aspect ratios",
            aliases = listOf("labs", "fold", "foldable", "aspect ratio", "rotate apps", "samsung labs"),
            actions = listOf("com.samsung.settings.LABS_SETTINGS", "com.samsung.settings.USEFUL_FEATURE_MAIN_SETTINGS"),
            iconRes = R.drawable.splitscreen_right_20px,
            quickPin = true,
        ),
        SystemSettingEntry(
            id = "cover_continuity",
            title = "Continue Apps on Cover Screen",
            category = "Foldable · Display",
            subtitle = "Choose apps that stay open when folding",
            aliases = listOf("cover screen", "continue apps", "front screen", "folding", "continuity"),
            actions = listOf("com.samsung.settings.FRONT_SCREEN_APPS_SETTINGS", Settings.ACTION_DISPLAY_SETTINGS),
            iconRes = R.drawable.splitscreen_right_20px,
            quickPin = true,
        ),
        SystemSettingEntry(
            id = "multi_window",
            title = "Multi Window",
            category = "Foldable · Advanced",
            subtitle = "Swipe for split screen & pop-up view",
            aliases = listOf("multi window", "split screen", "popup view", "multitasking"),
            actions = listOf("com.samsung.settings.MULTIWINDOW_SETTINGS", "com.samsung.settings.LABS_SETTINGS"),
            iconRes = R.drawable.splitscreen_right_20px,
        ),
        SystemSettingEntry(
            id = "taskbar",
            title = "Taskbar",
            category = "Foldable · Display",
            subtitle = "Unfolded bottom taskbar & recent apps",
            aliases = listOf("taskbar", "dock bar", "recent apps bar"),
            actions = listOf("android.settings.TASK_BAR_SETTINGS", Settings.ACTION_DISPLAY_SETTINGS),
            iconRes = R.drawable.splitscreen_top_20px,
        ),
        SystemSettingEntry(
            id = "flex_panel",
            title = "Flex Mode Panel",
            category = "Foldable · Labs",
            subtitle = "Half-folded touchpad & controls",
            aliases = listOf("flex", "flex mode", "flex panel", "touchpad"),
            actions = listOf("com.samsung.settings.FLEX_PANEL_SETTINGS", "com.samsung.settings.LABS_SETTINGS"),
            iconRes = R.drawable.splitscreen_top_20px,
        ),
        SystemSettingEntry(
            id = "navigation_bar",
            title = "Navigation Bar",
            category = "Display · Navigation",
            subtitle = "Swipe gestures vs 3-button layout",
            aliases = listOf("nav", "navigation bar", "gestures", "buttons", "back gesture", "circle to search"),
            actions = listOf("com.samsung.settings.NAVIGATION_BAR_SETTING", Settings.ACTION_DISPLAY_SETTINGS),
            iconRes = R.drawable.gesture_24px,
        ),
        SystemSettingEntry(
            id = "side_button",
            title = "Side Button",
            category = "Advanced · Hardware",
            subtitle = "Double press & long press power button",
            aliases = listOf("side button", "power button", "side key", "double press", "bixby button"),
            actions = listOf("com.samsung.android.intent.action.SIDE_KEY_SETTINGS", "com.samsung.settings.CUSTOMIZE_KEY_SETTINGS"),
            iconRes = R.drawable.action_key_24px,
        ),
        SystemSettingEntry(
            id = "motions_gestures",
            title = "Motions & Gestures",
            category = "Advanced",
            subtitle = "Double tap to wake, lift to wake & palm swipe",
            aliases = listOf("motions", "gestures", "double tap", "lift to wake", "palm swipe"),
            actions = listOf("com.samsung.settings.MOTION_AND_GESTURE_SETTINGS"),
            iconRes = R.drawable.gesture_24px,
        ),

        // ─── Display (direct sub-screens) ─────────────────────────────────────
        SystemSettingEntry(
            id = "refresh_rate",
            title = "Motion Smoothness (120Hz)",
            category = "Display · Refresh Rate",
            subtitle = "Adaptive 120Hz vs Standard 60Hz",
            aliases = listOf("refresh", "refresh rate", "120hz", "60hz", "hz", "motion smoothness", "smoothness"),
            component = "com.android.settings" to "com.android.settings.Settings\$HighRefreshRatesSettingsActivity",
            actions = listOf(Settings.ACTION_DISPLAY_SETTINGS),
            highlightKey = "refresh_rate",
            iconRes = R.drawable.light_mode_24px,
            quickPin = true,
            toggle = SystemToggle.HighRefreshRate,
        ),
        SystemSettingEntry(
            id = "dark_mode",
            title = "Dark Mode",
            category = "Display · Theme",
            subtitle = "Dark mode toggle & sunset schedule",
            aliases = listOf("dark", "dark mode", "light mode", "theme", "night mode"),
            actions = listOf("android.settings.DARK_THEME_SETTINGS", "android.settings.DARK_MODE_SETTINGS", Settings.ACTION_DISPLAY_SETTINGS),
            highlightKey = "dark_mode",
            iconRes = R.drawable.dark_mode_24px,
            quickPin = true,
        ),
        SystemSettingEntry(
            id = "eye_comfort",
            title = "Eye Comfort Shield",
            category = "Display · Night Light",
            subtitle = "Blue light filter & adaptive warmth",
            aliases = listOf("eye comfort", "night light", "blue light", "warm", "filter"),
            actions = listOf(Settings.ACTION_NIGHT_DISPLAY_SETTINGS, Settings.ACTION_DISPLAY_SETTINGS),
            iconRes = R.drawable.eyeglasses_24px,
        ),
        SystemSettingEntry(
            id = "screen_timeout",
            title = "Screen Timeout",
            category = "Display · Sleep",
            subtitle = "Auto-lock sleep delay",
            aliases = listOf("timeout", "screen timeout", "sleep", "auto lock"),
            actions = listOf("android.settings.SCREEN_TIMEOUT_SETTINGS", "com.samsung.settings.ScreenTimeout", Settings.ACTION_DISPLAY_SETTINGS),
            iconRes = R.drawable.schedule_24px,
        ),
        SystemSettingEntry(
            id = "screen_zoom",
            title = "Screen Zoom",
            category = "Display · Scaling",
            subtitle = "Display density & UI scale",
            aliases = listOf("zoom", "screen zoom", "scale", "display size", "density"),
            actions = listOf("com.samsung.settings.ScreenSize", Settings.ACTION_DISPLAY_SETTINGS),
            iconRes = R.drawable.light_mode_24px,
        ),
        SystemSettingEntry(
            id = "font_size",
            title = "Font Size & Style",
            category = "Display · Typography",
            subtitle = "System font size, bold & typeface",
            aliases = listOf("font", "font size", "text size", "bold font", "typeface"),
            actions = listOf("com.samsung.settings.FontPreview", Settings.ACTION_DISPLAY_SETTINGS),
            iconRes = R.drawable.light_mode_24px,
        ),
        SystemSettingEntry(
            id = "screen_mode",
            title = "Screen Mode (Vivid / Natural)",
            category = "Display · Color",
            subtitle = "Color gamut & white balance",
            aliases = listOf("screen mode", "vivid", "natural", "color", "white balance"),
            actions = listOf("com.samsung.settings.SCREEN_MODE_SETTINGS", Settings.ACTION_DISPLAY_SETTINGS),
            iconRes = R.drawable.light_mode_24px,
        ),
        SystemSettingEntry(
            id = "adaptive_brightness",
            title = "Adaptive Brightness",
            category = "Display · Brightness",
            subtitle = "Auto brightness & extra dim",
            aliases = listOf("brightness", "adaptive brightness", "auto brightness"),
            actions = listOf("android.settings.ADAPTIVE_BRIGHTNESS_SETTINGS", Settings.ACTION_DISPLAY_SETTINGS),
            iconRes = R.drawable.light_mode_24px,
        ),
        SystemSettingEntry(
            id = "auto_rotate",
            title = "Auto-Rotate",
            category = "Display · Rotation",
            subtitle = "Screen rotation settings",
            aliases = listOf("rotate", "auto rotate", "rotation", "landscape", "portrait"),
            actions = listOf("android.settings.AUTO_ROTATE_SETTINGS", Settings.ACTION_DISPLAY_SETTINGS),
            iconRes = R.drawable.light_mode_24px,
            toggle = SystemToggle.AutoRotate,
        ),
        SystemSettingEntry(
            id = "display",
            title = "Display Settings",
            category = "Display",
            subtitle = "All display, brightness & screen options",
            aliases = listOf("display", "screen"),
            actions = listOf(Settings.ACTION_DISPLAY_SETTINGS),
            iconRes = R.drawable.light_mode_24px,
        ),

        // ─── Rows inside Developer options ────────────────────────────────────
        SystemSettingEntry(
            id = "wireless_debugging",
            title = "Wireless Debugging",
            category = "Developer",
            subtitle = "ADB over Wi-Fi pairing & port",
            aliases = listOf("wd", "wireless debugging", "wireless adb", "adb wifi", "wifi adb", "pair adb"),
            actions = listOf(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),
            highlightKey = "toggle_adb_wireless",
            within = "Developer options",
            iconRes = R.drawable.terminal_24px,
            quickPin = true,
            toggle = SystemToggle.WirelessDebugging,
        ),
        SystemSettingEntry(
            id = "usb_debugging",
            title = "USB Debugging",
            category = "Developer",
            subtitle = "ADB over USB",
            aliases = listOf("adb", "usb debugging", "usb debug", "debug"),
            actions = listOf(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),
            highlightKey = "enable_adb",
            within = "Developer options",
            iconRes = R.drawable.terminal_24px,
        ),
        SystemSettingEntry(
            id = "minimum_width",
            title = "Minimum Width (DPI)",
            category = "Developer",
            subtitle = "Smallest width in dp",
            aliases = listOf("dpi", "minimum width", "smallest width", "dp"),
            actions = listOf(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),
            highlightKey = "smallest_width",
            within = "Developer options",
            iconRes = R.drawable.terminal_24px,
        ),
        SystemSettingEntry(
            id = "window_animation_scale",
            title = "Window Animation Scale",
            category = "Developer",
            subtitle = "Window transition animation speed",
            aliases = listOf("window animation", "animation scale", "scale", "0.5x", "faster"),
            actions = listOf(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),
            highlightKey = "window_animation_scale",
            within = "Developer options",
            iconRes = R.drawable.terminal_24px,
        ),
        SystemSettingEntry(
            id = "transition_animation_scale",
            title = "Transition Animation Scale",
            category = "Developer",
            subtitle = "Activity transition animation speed",
            aliases = listOf("transition animation", "transition scale", "animation scale", "scale", "0.5x"),
            actions = listOf(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),
            highlightKey = "transition_animation_scale",
            within = "Developer options",
            iconRes = R.drawable.terminal_24px,
        ),
        SystemSettingEntry(
            id = "animator_duration_scale",
            title = "Animator Duration Scale",
            category = "Developer",
            subtitle = "UI animator speed across apps",
            aliases = listOf("animator duration", "animator scale", "animation scale", "scale", "0.5x"),
            actions = listOf(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),
            highlightKey = "animator_duration_scale_pref_key",
            within = "Developer options",
            iconRes = R.drawable.terminal_24px,
        ),
        SystemSettingEntry(
            id = "show_refresh_rate",
            title = "Show Refresh Rate Overlay",
            category = "Developer",
            subtitle = "Live Hz FPS counter overlay",
            aliases = listOf("fps", "show refresh rate", "hz overlay"),
            actions = listOf(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),
            highlightKey = "show_refresh_rate",
            within = "Developer options",
            iconRes = R.drawable.terminal_24px,
        ),
        SystemSettingEntry(
            id = "developer",
            title = "Developer Options",
            category = "Developer",
            subtitle = "All debugging, rendering & system flags",
            aliases = listOf("dev", "developer", "developer options"),
            actions = listOf(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),
            iconRes = R.drawable.code_24px,
        ),

        // ─── Notifications & Sound (deep sub-screens) ─────────────────────────
        SystemSettingEntry(
            id = "notif_history",
            title = "Notification History",
            category = "Notifications · Deep",
            subtitle = "Dismissed & snoozed notifications log",
            aliases = listOf("notification history", "notif history", "dismissed", "past notifications", "history"),
            actions = listOf("android.settings.NOTIFICATION_HISTORY", "android.settings.ALL_APPS_NOTIFICATION_SETTINGS"),
            iconRes = R.drawable.notifications_24px,
            quickPin = true,
        ),
        SystemSettingEntry(
            id = "app_notifications",
            title = "App Notifications",
            category = "Notifications",
            subtitle = "Toggle notifications per app",
            aliases = listOf("notifications", "app notifications", "alerts", "mute app"),
            actions = listOf("android.settings.ALL_APPS_NOTIFICATION_SETTINGS", "android.settings.NOTIFICATION_SETTINGS"),
            iconRes = R.drawable.notifications_24px,
        ),
        SystemSettingEntry(
            id = "dnd",
            title = "Do Not Disturb",
            category = "Notifications · Focus",
            subtitle = "Silence alerts, exceptions & schedules",
            aliases = listOf("dnd", "do not disturb", "silent", "mute", "focus"),
            actions = listOf("android.settings.ZEN_MODE_SETTINGS", Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS),
            iconRes = R.drawable.notifications_24px,
            quickPin = true,
            toggle = SystemToggle.DoNotDisturb,
        ),
        SystemSettingEntry(
            id = "notif_listener",
            title = "Notification Access",
            category = "Notifications · Special",
            subtitle = "Apps allowed to read notifications",
            aliases = listOf("notification access", "notification listener", "read notifications"),
            actions = listOf(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
            iconRes = R.drawable.notifications_24px,
        ),
        SystemSettingEntry(
            id = "status_bar",
            title = "Status Bar",
            category = "Notifications · Display",
            subtitle = "Battery percentage & notification icons",
            aliases = listOf("status bar", "battery percentage", "status icons"),
            actions = listOf("com.samsung.settings.STATUS_BAR_SETTINGS"),
            iconRes = R.drawable.notifications_24px,
        ),
        SystemSettingEntry(
            id = "app_icon_badges",
            title = "App Icon Badges",
            category = "Notifications",
            subtitle = "Dot vs number badges on icons",
            aliases = listOf("badges", "icon badges", "unread count"),
            actions = listOf("com.samsung.settings.APP_ICON_BADGES_SETTINGS"),
            iconRes = R.drawable.notifications_24px,
        ),
        SystemSettingEntry(
            id = "volume_panel",
            title = "Volume Controls",
            category = "Sound · Quick Panel",
            subtitle = "Media, ring, alarm & call sliders",
            aliases = listOf("volume", "media volume", "ring volume", "alarm volume"),
            actions = listOf("android.settings.panel.action.VOLUME", Settings.ACTION_SOUND_SETTINGS),
            iconRes = R.drawable.tune_24px,
        ),
        SystemSettingEntry(
            id = "sound",
            title = "Sound & Vibration",
            category = "Sound",
            subtitle = "Ringtone, haptics & Dolby Atmos",
            aliases = listOf("sound", "audio", "ringtone", "vibrate", "haptics", "dolby"),
            actions = listOf(Settings.ACTION_SOUND_SETTINGS),
            iconRes = R.drawable.tune_24px,
        ),

        // ─── Battery & Storage ────────────────────────────────────────────────
        SystemSettingEntry(
            id = "battery_saver",
            title = "Power Saving Mode",
            category = "Battery · Deep",
            subtitle = "Power saving limits & toggles",
            aliases = listOf("power saving", "battery saver", "low power", "saver"),
            actions = listOf("android.settings.BATTERY_SAVER_SETTINGS", Intent.ACTION_POWER_USAGE_SUMMARY),
            iconRes = R.drawable.battery_full_24px,
        ),
        SystemSettingEntry(
            id = "battery_info",
            title = "Battery Health & Info",
            category = "Battery · Deep",
            subtitle = "Battery capacity, status & charge info",
            aliases = listOf("battery info", "battery health", "charging", "battery"),
            actions = listOf("com.samsung.settings.BATTERY_INFORMATION", Intent.ACTION_POWER_USAGE_SUMMARY),
            iconRes = R.drawable.battery_full_24px,
            quickPin = true,
        ),
        SystemSettingEntry(
            id = "app_battery",
            title = "App Battery Optimization",
            category = "Battery · Apps",
            subtitle = "Unrestricted vs sleeping background apps",
            aliases = listOf("battery optimization", "sleeping apps", "unrestricted", "background battery"),
            actions = listOf(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS, Intent.ACTION_POWER_USAGE_SUMMARY),
            iconRes = R.drawable.battery_full_24px,
        ),
        SystemSettingEntry(
            id = "storage",
            title = "Storage",
            category = "Device Care",
            subtitle = "Space usage, large files & cache",
            aliases = listOf("storage", "disk", "space", "memory"),
            actions = listOf(Settings.ACTION_INTERNAL_STORAGE_SETTINGS),
            iconRes = R.drawable.folder_24px,
            quickPin = true,
        ),

        // ─── Apps, Security, Biometrics & System ──────────────────────────────
        SystemSettingEntry(
            id = "default_apps",
            title = "Default Apps (Home / Browser)",
            category = "Apps · Deep",
            subtitle = "Default launcher, browser & assistant",
            aliases = listOf("default apps", "home app", "launcher", "default browser", "assistant"),
            actions = listOf(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
            highlightKey = "default_home",
            iconRes = R.drawable.apps_24px,
            quickPin = true,
        ),
        SystemSettingEntry(
            id = "apps",
            title = "Apps",
            category = "Apps",
            subtitle = "Installed apps, force stop & permissions",
            aliases = listOf("apps", "applications", "uninstall", "manage apps"),
            actions = listOf(Settings.ACTION_APPLICATION_SETTINGS),
            iconRes = R.drawable.apps_24px,
        ),
        SystemSettingEntry(
            id = "special_access",
            title = "Special App Access",
            category = "Apps · Deep",
            subtitle = "All files, overlay, PiP & alarms",
            aliases = listOf("special access", "special permissions", "appear on top"),
            actions = listOf("android.settings.SPECIAL_ACCESS_SETTINGS", Settings.ACTION_APPLICATION_SETTINGS),
            iconRes = R.drawable.lock_24px,
        ),
        SystemSettingEntry(
            id = "unknown_apps",
            title = "Install Unknown Apps",
            category = "Apps · Special",
            subtitle = "APK sideload permissions per app",
            aliases = listOf("unknown apps", "sideload", "apk install", "install unknown"),
            actions = listOf("android.settings.MANAGE_UNKNOWN_APP_SOURCES", "android.settings.SPECIAL_ACCESS_SETTINGS"),
            iconRes = R.drawable.apps_24px,
        ),
        SystemSettingEntry(
            id = "all_files_access",
            title = "All Files Access",
            category = "Apps · Special",
            subtitle = "Apps allowed full storage access",
            aliases = listOf("all files", "storage access", "files permission"),
            actions = listOf("android.settings.MANAGE_ALL_FILES_ACCESS_PERMISSION", "android.settings.SPECIAL_ACCESS_SETTINGS"),
            iconRes = R.drawable.folder_24px,
        ),
        SystemSettingEntry(
            id = "pip_settings",
            title = "Picture-in-Picture",
            category = "Apps · Special",
            subtitle = "Floating video apps (YouTube, Maps)",
            aliases = listOf("pip", "picture in picture", "floating video"),
            actions = listOf("android.settings.PICTURE_IN_PICTURE_SETTINGS", "android.settings.SPECIAL_ACCESS_SETTINGS"),
            iconRes = R.drawable.apps_24px,
        ),
        SystemSettingEntry(
            id = "overlay",
            title = "Appear on Top (Overlay)",
            category = "Apps · Special",
            subtitle = "Apps allowed to draw over other apps",
            aliases = listOf("overlay", "appear on top", "draw over"),
            actions = listOf(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, "android.settings.SPECIAL_ACCESS_SETTINGS"),
            iconRes = R.drawable.apps_24px,
        ),
        SystemSettingEntry(
            id = "fingerprints",
            title = "Fingerprints",
            category = "Security · Biometrics",
            subtitle = "Add or manage registered fingerprints",
            aliases = listOf("fingerprint", "fingerprints", "touch id", "biometric"),
            actions = listOf("android.settings.FINGERPRINT_SETTINGS", "com.samsung.settings.BIOMETRICS_SETTINGS", Settings.ACTION_SECURITY_SETTINGS),
            iconRes = R.drawable.lock_24px,
        ),
        SystemSettingEntry(
            id = "biometrics",
            title = "Biometrics & Security",
            category = "Security",
            subtitle = "Face recognition, fingerprints & Knox",
            aliases = listOf("biometrics", "face unlock", "security", "knox"),
            actions = listOf("com.samsung.settings.BIOMETRICS_SETTINGS", Settings.ACTION_SECURITY_SETTINGS),
            iconRes = R.drawable.lock_24px,
        ),
        SystemSettingEntry(
            id = "lock_screen",
            title = "Lock Screen & AOD",
            category = "Lock Screen",
            subtitle = "Screen lock type, Always On Display & widgets",
            aliases = listOf("lock screen", "aod", "always on display", "pin", "password", "pattern"),
            actions = listOf("android.settings.LOCK_SCREEN_SETTINGS", "com.samsung.settings.SECURED_LOCK_SETTINGS"),
            iconRes = R.drawable.lock_24px,
        ),
        SystemSettingEntry(
            id = "privacy",
            title = "Privacy & Permissions",
            category = "Security · Privacy",
            subtitle = "Permission manager, camera & mic access",
            aliases = listOf("privacy", "permissions", "microphone", "camera access", "more privacy"),
            actions = listOf(Settings.ACTION_PRIVACY_SETTINGS, "com.android.settings.MORE_SECURITY_PRIVACY_SETTINGS"),
            iconRes = R.drawable.lock_24px,
        ),
        SystemSettingEntry(
            id = "location",
            title = "Location",
            category = "Location",
            subtitle = "GPS & app location permissions",
            aliases = listOf("location", "gps"),
            actions = listOf(Settings.ACTION_LOCATION_SOURCE_SETTINGS),
            iconRes = R.drawable.location_on_24px,
        ),
        SystemSettingEntry(
            id = "keyboard",
            title = "Keyboard & Input",
            category = "General Management",
            subtitle = "Gboard, voice typing & autofill",
            aliases = listOf("keyboard", "gboard", "input", "typing", "autofill"),
            actions = listOf(Settings.ACTION_INPUT_METHOD_SETTINGS),
            iconRes = R.drawable.keyboard_24px,
        ),
        SystemSettingEntry(
            id = "date",
            title = "Date & Time",
            category = "General Management",
            subtitle = "Timezone, 24-hour & automatic clock",
            aliases = listOf("date", "time", "timezone", "clock", "24h"),
            actions = listOf(Settings.ACTION_DATE_SETTINGS),
            iconRes = R.drawable.schedule_24px,
        ),
        SystemSettingEntry(
            id = "language",
            title = "Language & Region",
            category = "General Management",
            subtitle = "System languages & regional formats",
            aliases = listOf("language", "locale", "region"),
            actions = listOf(Settings.ACTION_LOCALE_SETTINGS),
            iconRes = R.drawable.public_24px,
        ),
        SystemSettingEntry(
            id = "software_update",
            title = "Software Update",
            category = "System · Updates",
            subtitle = "One UI & Android security updates",
            aliases = listOf("update", "software update", "one ui", "ota", "patch"),
            actions = listOf("com.samsung.settings.SOFTWARE_UPDATE_SETTINGS", Settings.ACTION_DEVICE_INFO_SETTINGS),
            iconRes = R.drawable.settings_backup_restore_24px,
        ),
        SystemSettingEntry(
            id = "accounts",
            title = "Accounts & Backup",
            category = "Accounts",
            subtitle = "Google, Samsung account & passkeys",
            aliases = listOf("accounts", "sync", "backup", "passkeys", "google account"),
            actions = listOf(Settings.ACTION_SYNC_SETTINGS),
            iconRes = R.drawable.person_24px,
        ),
        SystemSettingEntry(
            id = "accessibility",
            title = "Accessibility",
            category = "Accessibility",
            subtitle = "Installed services, captions & vision",
            aliases = listOf("accessibility", "talkback", "captions", "screen reader"),
            actions = listOf(Settings.ACTION_ACCESSIBILITY_SETTINGS),
            iconRes = R.drawable.tune_24px,
        ),
        SystemSettingEntry(
            id = "usage",
            title = "Usage Data Access",
            category = "Apps · Special",
            subtitle = "Apps allowed to read screen usage",
            aliases = listOf("usage", "wellbeing", "screen time"),
            actions = listOf(Settings.ACTION_USAGE_ACCESS_SETTINGS),
            iconRes = R.drawable.info_24px,
        ),
        SystemSettingEntry(
            id = "cast",
            title = "Smart View / Cast",
            category = "Connections",
            subtitle = "Wireless display & screen mirroring",
            aliases = listOf("cast", "mirror", "smart view", "chromecast", "tv"),
            actions = listOf(Settings.ACTION_CAST_SETTINGS),
            iconRes = R.drawable.open_in_new_24px,
        ),
        SystemSettingEntry(
            id = "trusted_certs",
            title = "Trusted Credentials",
            category = "Security · Certificates",
            subtitle = "System & user CA certificates",
            aliases = listOf("certs", "certificates", "ca", "trusted credentials"),
            actions = listOf("com.android.settings.TRUSTED_CREDENTIALS", Settings.ACTION_SECURITY_SETTINGS),
            iconRes = R.drawable.lock_24px,
        ),
        SystemSettingEntry(
            id = "about",
            title = "About Phone",
            category = "System",
            subtitle = "Model, Android version & build number",
            aliases = listOf("about", "device info", "android version", "build number", "imei", "model"),
            actions = listOf(Settings.ACTION_DEVICE_INFO_SETTINGS),
            iconRes = R.drawable.info_24px,
        ),
        // ─── Switches with no screen of their own, or a better one ────────────
        SystemSettingEntry(
            id = "flashlight",
            title = "Flashlight",
            category = "Quick toggle",
            subtitle = "Turn the torch on or off",
            aliases = listOf("flashlight", "torch", "flash", "light", "lamp"),
            actions = emptyList(),
            iconRes = R.drawable.flashlight_on_24px,
            quickPin = true,
            toggle = SystemToggle.Flashlight,
        ),
        SystemSettingEntry(
            id = "mute_ringer",
            title = "Mute Ringer",
            category = "Quick toggle",
            subtitle = "Silence or restore the ringer",
            aliases = listOf("mute", "unmute", "ringer", "silent", "vibrate", "ring", "sound off"),
            actions = listOf(Settings.ACTION_SOUND_SETTINGS),
            iconRes = R.drawable.volume_off_24px,
            quickPin = true,
            toggle = SystemToggle.RingerMute,
        ),
        SystemSettingEntry(
            id = "always_on_display",
            title = "Always On Display",
            category = "Lock Screen",
            subtitle = "Clock and notifications while the screen is off",
            aliases = listOf("aod", "always on display", "always on", "ambient display"),
            actions = listOf(
                "com.samsung.settings.ALWAYS_ON_DISPLAY_SETTINGS",
                "android.settings.LOCK_SCREEN_SETTINGS",
                Settings.ACTION_DISPLAY_SETTINGS,
            ),
            iconRes = R.drawable.lock_24px,
            toggle = SystemToggle.AlwaysOnDisplay,
        ),
        SystemSettingEntry(
            id = "all_settings",
            title = "System Settings",
            category = "System",
            subtitle = "Open Android Settings home",
            aliases = listOf("settings", "system settings", "preferences"),
            actions = listOf(Settings.ACTION_SETTINGS),
            iconRes = R.drawable.settings_24px,
        ),
    )

    private val resolutions = ConcurrentHashMap<String, SettingResolution>()

    @Volatile
    private var available: List<SystemSettingEntry>? = null

    @Volatile
    private var indexedBlobs: List<Pair<SystemSettingEntry, String>>? = null

    @Volatile
    private var discovered: List<SystemSettingEntry>? = null

    /**
     * Finds what [entry] opens on this device. Resolved once per entry and remembered: the set of
     * Settings screens does not change while the launcher is running.
     */
    fun resolve(context: Context, entry: SystemSettingEntry): SettingResolution {
        // Dynamic per-query entries (per-app settings, native search) are not cached.
        if (entry.packageName != null || entry.searchQuery != null) return resolveNow(context, entry)
        return resolutions.getOrPut(entry.id) { resolveNow(context, entry) }
    }

    private fun resolveNow(context: Context, entry: SystemSettingEntry): SettingResolution {
        val pm = context.packageManager
        val candidates = entry.candidateIntents()
        val index = candidates.indexOfFirst { it.resolveActivity(pm) != null }
        return SettingResolution(
            intent = candidates.getOrNull(index),
            exact = index == 0,
        )
    }

    /** The entries that open or switch something on this device, the hand-written ones first. */
    fun available(context: Context): List<SystemSettingEntry> {
        available?.let { return it }
        val appContext = context.applicationContext
        val known = entries.filter { entry ->
            val toggle = entry.toggle
            resolve(appContext, entry).intent != null ||
                    (toggle != null && SystemToggleEngine.status(appContext, toggle) != ToggleStatus.Unavailable)
        }
        return (known + discovered.orEmpty()).also {
            available = it
            indexedBlobs = null
        }
    }

    /**
     * Fast pre-filter over [available] so searching 1,500+ discovered settings stays sub-millisecond
     * on every keystroke before [de.mm20.launcher2.ui.launcher.search.rank.SearchRanker] runs full
     * precision scoring and typo matching.
     */
    fun matching(context: Context, query: String): List<SystemSettingEntry> {
        val all = available(context)
        val trimmed = query.trim().lowercase()
        if (trimmed.isEmpty()) return all
        val blobs = indexedBlobs ?: all.map { entry ->
            entry to buildSearchBlob(entry)
        }.also { indexedBlobs = it }
        return filterCandidates(blobs, trimmed)
    }

    internal fun buildSearchBlob(entry: SystemSettingEntry): String = buildString {
        append(entry.title.lowercase())
        append(' ')
        append(entry.category.lowercase())
        if (entry.aliases.isNotEmpty()) {
            for (alias in entry.aliases) {
                append(' ')
                append(alias.lowercase())
            }
        }
    }

    /**
     * Keeps every setting whose [blob] contains all query tokens, OR (for queries of 5+ chars where
     * typo matching is enabled) contains a 3-char prefix/middle/suffix probe so 1–2 edit typos still
     * reach the ranker.
     */
    internal fun filterCandidates(
        blobs: List<Pair<SystemSettingEntry, String>>,
        lowerQuery: String,
    ): List<SystemSettingEntry> {
        val tokens = lowerQuery.split(' ').filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return blobs.map { it.first }
        val allowTypoProbes = tokens.size == 1 && tokens[0].length >= 5
        val probeHead = if (allowTypoProbes) tokens[0].substring(0, 3) else ""
        val probeTail = if (allowTypoProbes) tokens[0].substring(tokens[0].length - 3) else ""

        val out = ArrayList<SystemSettingEntry>(32)
        for ((entry, blob) in blobs) {
            var matchAll = true
            for (token in tokens) {
                if (!blob.contains(token)) {
                    matchAll = false
                    break
                }
            }
            if (matchAll || (allowTypoProbes && (blob.contains(probeHead) || blob.contains(probeTail)))) {
                out += entry
            }
        }
        return out
    }

    /**
     * Adds every screen and preference row the Settings app exports that is not already listed.
     * Looks once, off the main thread. Returns true if anything was added.
     */
    suspend fun discover(context: Context): Boolean {
        if (discovered != null) return false
        val found = withContext(Dispatchers.IO) {
            SettingsDiscovery.discover(context.applicationContext, entries)
        }
        discovered = found
        available = null
        indexedBlobs = null
        return found.isNotEmpty()
    }

    /** Fallback jump into Samsung/Android's native Settings search, pre-filled with [query]. */
    fun nativeSearchEntry(query: String): SystemSettingEntry = SystemSettingEntry(
        id = "settings:native-search",
        title = "Search \"$query\" in Settings",
        category = "System",
        subtitle = "Open Android Settings search",
        aliases = emptyList(),
        actions = listOf(
            "android.settings.APP_SEARCH_SETTINGS",
            "com.android.settings.action.SETTINGS_SEARCH",
            Settings.ACTION_SETTINGS,
        ),
        iconRes = R.drawable.settings_24px,
        searchQuery = query.trim(),
    )

    /** The page of an app's settings that [match] asks for. */
    fun appEntry(match: AppVerbMatch, rank: Int): SystemSettingEntry {
        val verb = match.verb
        return SystemSettingEntry(
            id = "app:$rank:${match.app.packageName}:${verb.name}",
            title = "${match.app.label} · ${verb.label}",
            category = "App settings",
            subtitle = match.app.packageName,
            aliases = emptyList(),
            actions = when (verb) {
                AppSettingsVerb.Notifications -> listOf(
                    Settings.ACTION_APP_NOTIFICATION_SETTINGS,
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                )

                else -> listOf(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            },
            iconRes = when (verb) {
                AppSettingsVerb.Notifications -> R.drawable.notifications_24px
                AppSettingsVerb.Permissions -> R.drawable.lock_24px
                AppSettingsVerb.Storage -> R.drawable.folder_24px
                AppSettingsVerb.Battery -> R.drawable.battery_full_24px
                AppSettingsVerb.Info -> R.drawable.info_24px
            },
            within = "App info".takeUnless { verb.opensExactPage },
            packageName = match.app.packageName,
        )
    }

    /**
     * What to tell the user when [entry] does not open exactly what its title says, or null if it
     * does.
     */
    fun destinationNote(context: Context, entry: SystemSettingEntry): String? {
        return when {
            entry.within != null -> "In ${entry.within}"
            entry.actions.isEmpty() && entry.component == null -> null
            !resolve(context, entry).exact -> "Opens the closest screen"
            else -> null
        }
    }

    fun quickSettings(context: Context): List<SystemSettingEntry> =
        available(context).filter { it.quickPin }
}
