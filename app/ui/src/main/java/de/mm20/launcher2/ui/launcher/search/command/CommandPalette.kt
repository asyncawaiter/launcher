package de.mm20.launcher2.ui.launcher.search.command

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import de.mm20.launcher2.ktx.tryStartActivity
import de.mm20.launcher2.notifications.Notification
import de.mm20.launcher2.search.ResultScore
import de.mm20.launcher2.ui.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URLEncoder

enum class CommandScope(
    @StringRes val labelRes: Int,
    @DrawableRes val iconRes: Int,
) {
    All(R.string.search_scope_all, R.drawable.search_24px),
    Apps(R.string.search_scope_apps, R.drawable.apps_20px),
    People(R.string.search_scope_people, R.drawable.person_20px),
    Calendar(R.string.search_scope_calendar, R.drawable.today_20px),
    Files(R.string.search_scope_files, R.drawable.description_20px),
    Settings(R.string.search_scope_settings, R.drawable.settings_20px),
    Alerts(R.string.search_scope_alerts, R.drawable.notifications_24px);

    companion object {
        val deckScopes: List<CommandScope> = listOf(
            Apps,
            People,
            Calendar,
            Files,
            Settings,
            Alerts,
        )
    }
}

enum class DispatchTarget(
    val id: String,
    val label: String,
    val shortLabel: String,
    val bangs: List<String>,
    @DrawableRes val iconRes: Int,
    val tintUnspecified: Boolean = false,
) {
    Google(
        id = "google",
        label = "Google",
        shortLabel = "Google",
        bangs = listOf("g", "google"),
        iconRes = R.drawable.ic_google_g_20dp,
        tintUnspecified = true,
    ),
    Gemini(
        id = "gemini",
        label = "Gemini",
        shortLabel = "Gemini",
        bangs = listOf("gem", "gemini"),
        iconRes = R.drawable.ic_gemini_voice_20dp,
    ),
    Claude(
        id = "claude",
        label = "Claude",
        shortLabel = "Claude",
        bangs = listOf("cl", "claude"),
        iconRes = R.drawable.auto_awesome_20dp,
    ),
    ChatGPT(
        id = "chatgpt",
        label = "ChatGPT",
        shortLabel = "GPT",
        bangs = listOf("gpt", "ai", "chatgpt"),
        iconRes = R.drawable.bolt_24px,
    ),
    Maps(
        id = "maps",
        label = "Maps",
        shortLabel = "Maps",
        bangs = listOf("m", "map", "maps"),
        iconRes = R.drawable.location_on_20px,
    ),
    YouTube(
        id = "youtube",
        label = "YouTube",
        shortLabel = "YT",
        bangs = listOf("yt", "youtube"),
        iconRes = R.drawable.play_circle_24px,
    ),
    PlayStore(
        id = "play",
        label = "Play Store",
        shortLabel = "Play",
        bangs = listOf("ps", "play"),
        iconRes = R.drawable.shopping_bag_24px,
    ),
    GitHub(
        id = "github",
        label = "GitHub",
        shortLabel = "GitHub",
        bangs = listOf("gh", "github"),
        iconRes = R.drawable.code_24px,
    ),
    Amazon(
        id = "amazon",
        label = "Amazon",
        shortLabel = "Amazon",
        bangs = listOf("amz", "amazon"),
        iconRes = R.drawable.shopping_bag_24px,
    ),
    Reddit(
        id = "reddit",
        label = "Reddit",
        shortLabel = "Reddit",
        bangs = listOf("r", "rd", "reddit"),
        iconRes = R.drawable.public_20px,
    );

    companion object {
        val coverDefaults: List<DispatchTarget> = listOf(
            Google, Gemini, Claude, Maps, YouTube, PlayStore
        )

        val unfoldedDefaults: List<DispatchTarget> = listOf(
            Google, Gemini, Claude, ChatGPT, Maps, YouTube, PlayStore, GitHub
        )

        fun byBang(token: String): DispatchTarget? {
            val lower = token.lowercase()
            return entries.firstOrNull { lower in it.bangs }
        }
    }
}

fun dispatchQueryToTarget(context: Context, target: DispatchTarget, rawQuery: String) {
    val query = rawQuery.trim()
    if (query.isEmpty()) return
    val encoded = URLEncoder.encode(query, "UTF-8")

    fun tryIntents(vararg intents: Intent?): Boolean {
        for (intent in intents) {
            if (intent == null) continue
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (intent.resolveActivity(context.packageManager) != null) {
                if (context.tryStartActivity(intent)) return true
            }
        }
        return false
    }

    fun sendTextToPackage(pkg: String, fallbackUrl: String): Boolean {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, query)
            setPackage(pkg)
        }
        if (tryIntents(sendIntent)) return true

        // Copy prompt to clipboard & open app if SEND isn't matched
        val launch = context.packageManager.getLaunchIntentForPackage(pkg)
        if (launch != null) {
            copyToClipboard(context, query, silent = true)
            Toast.makeText(
                context,
                context.getString(R.string.command_prompt_copied_opening, target.label),
                Toast.LENGTH_SHORT
            ).show()
            if (tryIntents(launch)) return true
        }
        return tryIntents(Intent(Intent.ACTION_VIEW, fallbackUrl.toUri()))
    }

    val launched = when (target) {
        DispatchTarget.Google -> tryIntents(
            Intent(Intent.ACTION_WEB_SEARCH).apply {
                putExtra("query", query)
                setPackage("com.google.android.googlequicksearchbox")
            },
            Intent(Intent.ACTION_VIEW, "https://www.google.com/search?q=$encoded".toUri()),
        )

        DispatchTarget.Gemini -> sendTextToPackage(
            pkg = "com.google.android.apps.bard",
            fallbackUrl = "https://gemini.google.com/app",
        )

        DispatchTarget.Claude -> sendTextToPackage(
            pkg = "com.anthropic.claude",
            fallbackUrl = "https://claude.ai/new?q=$encoded",
        )

        DispatchTarget.ChatGPT -> sendTextToPackage(
            pkg = "com.openai.chatgpt",
            fallbackUrl = "https://chatgpt.com/?q=$encoded",
        )

        DispatchTarget.Maps -> tryIntents(
            Intent(Intent.ACTION_VIEW, "geo:0,0?q=$encoded".toUri())
                .setPackage("com.google.android.apps.maps"),
            Intent(Intent.ACTION_VIEW, "https://maps.google.com/?q=$encoded".toUri()),
        )

        DispatchTarget.YouTube -> tryIntents(
            Intent(Intent.ACTION_VIEW, "https://www.youtube.com/results?search_query=$encoded".toUri())
                .setPackage("com.google.android.youtube"),
            Intent(Intent.ACTION_VIEW, "https://www.youtube.com/results?search_query=$encoded".toUri()),
        )

        DispatchTarget.PlayStore -> tryIntents(
            Intent(Intent.ACTION_VIEW, "market://search?q=$encoded&c=apps".toUri())
                .setPackage("com.android.vending"),
            Intent(Intent.ACTION_VIEW, "https://play.google.com/store/search?q=$encoded&c=apps".toUri()),
        )

        DispatchTarget.Amazon -> tryIntents(
            Intent(Intent.ACTION_VIEW, "https://www.amazon.com/s?k=$encoded".toUri())
                .setPackage("com.amazon.mShop.android.shopping"),
            Intent(Intent.ACTION_VIEW, "https://www.amazon.com/s?k=$encoded".toUri()),
        )

        DispatchTarget.Reddit -> tryIntents(
            Intent(Intent.ACTION_VIEW, "https://www.reddit.com/search/?q=$encoded".toUri())
                .setPackage("com.reddit.frontpage"),
            Intent(Intent.ACTION_VIEW, "https://www.reddit.com/search/?q=$encoded".toUri()),
        )

        DispatchTarget.GitHub -> tryIntents(
            Intent(Intent.ACTION_VIEW, "https://github.com/search?q=$encoded".toUri())
                .setPackage("com.github.android"),
            Intent(Intent.ACTION_VIEW, "https://github.com/search?q=$encoded".toUri()),
        )
    }

    if (!launched) {
        Toast.makeText(context, R.string.command_dispatch_failed, Toast.LENGTH_SHORT).show()
    }
}

sealed interface ParsedCommand {
    val badge: String
    val title: String
    val subtitle: String
    @get:DrawableRes val iconRes: Int

    fun execute(context: Context)

    data class DispatchBang(
        val target: DispatchTarget,
        val payload: String,
    ) : ParsedCommand {
        override val badge: String = target.label
        override val title: String = payload
        override val subtitle: String = "Search ${target.label}"
        override val iconRes: Int = target.iconRes

        override fun execute(context: Context) {
            dispatchQueryToTarget(context, target, payload)
        }
    }

    data class StartTimer(
        val totalSeconds: Int,
        val displayDuration: String,
        val label: String?,
    ) : ParsedCommand {
        override val badge: String = "Timer"
        override val title: String = "Start $displayDuration timer"
        override val subtitle: String = label?.takeIf { it.isNotBlank() } ?: "Android Clock"
        override val iconRes: Int = R.drawable.timer_24px

        override fun execute(context: Context) {
            val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, totalSeconds)
                if (!label.isNullOrBlank()) {
                    putExtra(AlarmClock.EXTRA_MESSAGE, label)
                }
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (!context.tryStartActivity(intent)) {
                Toast.makeText(context, R.string.command_dispatch_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    data class SetAlarm(
        val hour24: Int,
        val minute: Int,
        val displayTime: String,
        val label: String?,
    ) : ParsedCommand {
        override val badge: String = "Alarm"
        override val title: String = "Set alarm for $displayTime"
        override val subtitle: String = label?.takeIf { it.isNotBlank() } ?: "Android Clock"
        override val iconRes: Int = R.drawable.alarm_24px

        override fun execute(context: Context) {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour24)
                putExtra(AlarmClock.EXTRA_MINUTES, minute)
                if (!label.isNullOrBlank()) {
                    putExtra(AlarmClock.EXTRA_MESSAGE, label)
                }
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (!context.tryStartActivity(intent)) {
                Toast.makeText(context, R.string.command_dispatch_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    data class DirectWhatsApp(
        val digits: String,
        val displayNumber: String,
    ) : ParsedCommand {
        override val badge: String = "WhatsApp"
        override val title: String = "Message $displayNumber"
        override val subtitle: String = "Open WhatsApp chat directly"
        override val iconRes: Int = R.drawable.sms_24px

        override fun execute(context: Context) {
            val uri = "https://wa.me/$digits".toUri()
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.tryStartActivity(intent)
        }
    }

    data class DirectCall(
        val number: String,
    ) : ParsedCommand {
        override val badge: String = "Call"
        override val title: String = "Dial $number"
        override val subtitle: String = "Open Phone dialer"
        override val iconRes: Int = R.drawable.call_24px

        override fun execute(context: Context) {
            val intent = Intent(Intent.ACTION_DIAL, "tel:${Uri.encode(number)}".toUri()).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.tryStartActivity(intent)
        }
    }
}

object CommandParser {
    private val timerRegex = Regex(
        """^(?:t|timer)\s+(?:(\d+)\s*h(?:ours?|rs?)?)?\s*(?:(\d+)\s*m(?:ins?|inutes?)?)?\s*(?:(\d+)\s*s(?:ecs?|econds?)?)?(?:\s+(.*))?$""",
        RegexOption.IGNORE_CASE,
    )
    private val plainMinutesTimerRegex = Regex(
        """^(?:t|timer)\s+(\d+)(?:\s+(.*))?$""",
        RegexOption.IGNORE_CASE,
    )
    private val alarmRegex = Regex(
        """^(?:a|alarm)\s+(\d{1,2})(?::(\d{2}))?\s*(am|pm)?(?:\s+(.*))?$""",
        RegexOption.IGNORE_CASE,
    )
    private val directCallRegex = Regex("""^call\s+([+\d][\d\s\-()]{4,})$""", RegexOption.IGNORE_CASE)
    private val directWaRegex = Regex("""^wa\s+([+\d][\d\s\-()]{5,})$""", RegexOption.IGNORE_CASE)

    fun parse(rawQuery: String): ParsedCommand? {
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) return null

        // 1. Timer commands: "t 10m", "timer 1h 30m pasta", "t 45s", "timer 5"
        timerRegex.matchEntire(trimmed)?.let { m ->
            val h = m.groupValues[1].toIntOrNull() ?: 0
            val min = m.groupValues[2].toIntOrNull() ?: 0
            val sec = m.groupValues[3].toIntOrNull() ?: 0
            val total = h * 3600 + min * 60 + sec
            if (total > 0) {
                val parts = buildList {
                    if (h > 0) add("${h}h")
                    if (min > 0) add("${min}m")
                    if (sec > 0) add("${sec}s")
                }
                return ParsedCommand.StartTimer(
                    totalSeconds = total,
                    displayDuration = parts.joinToString(" "),
                    label = m.groupValues[4].trim().takeIf { it.isNotEmpty() },
                )
            }
        }
        plainMinutesTimerRegex.matchEntire(trimmed)?.let { m ->
            val mins = m.groupValues[1].toIntOrNull() ?: 0
            if (mins in 1..1440) {
                return ParsedCommand.StartTimer(
                    totalSeconds = mins * 60,
                    displayDuration = "${mins}m",
                    label = m.groupValues[2].trim().takeIf { it.isNotEmpty() },
                )
            }
        }

        // 2. Alarm commands: "a 7:30", "alarm 6:15 pm gym", "alarm 19:00"
        alarmRegex.matchEntire(trimmed)?.let { m ->
            var hour = m.groupValues[1].toIntOrNull() ?: return@let
            val minute = m.groupValues[2].toIntOrNull() ?: 0
            val amPm = m.groupValues[3].lowercase()
            if (minute !in 0..59) return@let
            when (amPm) {
                "pm" -> {
                    if (hour !in 1..12) return@let
                    if (hour < 12) hour += 12
                }
                "am" -> {
                    if (hour !in 1..12) return@let
                    if (hour == 12) hour = 0
                }
                else -> {
                    if (hour !in 0..23) return@let
                }
            }
            val display = String.format("%02d:%02d", hour, minute)
            return ParsedCommand.SetAlarm(
                hour24 = hour,
                minute = minute,
                displayTime = display,
                label = m.groupValues[4].trim().takeIf { it.isNotEmpty() },
            )
        }

        // 3. Direct call / WhatsApp by phone number
        directCallRegex.matchEntire(trimmed)?.let { m ->
            return ParsedCommand.DirectCall(m.groupValues[1].trim())
        }
        directWaRegex.matchEntire(trimmed)?.let { m ->
            val raw = m.groupValues[1].trim()
            val digits = raw.filter { it.isDigit() }
            if (digits.length >= 6) {
                return ParsedCommand.DirectWhatsApp(digits = digits, displayNumber = raw)
            }
        }

        // 4. Dispatch bangs: "<bang> <query>" (e.g. "m coffee", "yt dune", "cl explain flow")
        val spaceIdx = trimmed.indexOf(' ')
        if (spaceIdx > 0) {
            val prefix = trimmed.substring(0, spaceIdx)
            val payload = trimmed.substring(spaceIdx + 1).trim()
            if (payload.isNotEmpty()) {
                val target = DispatchTarget.byBang(prefix)
                if (target != null) {
                    return ParsedCommand.DispatchBang(target = target, payload = payload)
                }
            }
        }

        return null
    }
}

data class SystemSettingEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val aliases: List<String>,
    val action: String,
    @DrawableRes val iconRes: Int,
    val quickPin: Boolean = false,
) {
    fun launch(context: Context): Boolean {
        val intent = Intent(action).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (context.tryStartActivity(intent)) return true
        // Graceful fallback to main Settings
        return context.tryStartActivity(
            Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

object SystemSettingsIndex {
    val entries: List<SystemSettingEntry> = listOf(
        SystemSettingEntry(
            id = "wifi",
            title = "Wi-Fi",
            subtitle = "Networks & internet",
            aliases = listOf("wifi", "wlan", "internet", "network"),
            action = Settings.ACTION_WIFI_SETTINGS,
            iconRes = R.drawable.settings_24px,
            quickPin = true,
        ),
        SystemSettingEntry(
            id = "bluetooth",
            title = "Bluetooth",
            subtitle = "Connected devices & audio",
            aliases = listOf("bt", "bluetooth", "buds", "headphones", "devices", "pair"),
            action = Settings.ACTION_BLUETOOTH_SETTINGS,
            iconRes = R.drawable.settings_24px,
            quickPin = true,
        ),
        SystemSettingEntry(
            id = "hotspot",
            title = "Hotspot & Tethering",
            subtitle = "Mobile hotspot & USB tether",
            aliases = listOf("hotspot", "tether", "tethering", "mobile hotspot", "ap"),
            action = Settings.ACTION_WIRELESS_SETTINGS,
            iconRes = R.drawable.settings_24px,
            quickPin = true,
        ),
        SystemSettingEntry(
            id = "developer",
            title = "Developer Options",
            subtitle = "Wireless debugging, USB & ADB",
            aliases = listOf("dev", "developer", "adb", "usb debugging", "wireless debugging", "wd", "dpi"),
            action = Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS,
            iconRes = R.drawable.terminal_24px,
            quickPin = true,
        ),
        SystemSettingEntry(
            id = "display",
            title = "Display & Brightness",
            subtitle = "Dark mode, refresh rate & screen",
            aliases = listOf("display", "screen", "brightness", "dark mode", "light mode", "refresh", "font", "zoom"),
            action = Settings.ACTION_DISPLAY_SETTINGS,
            iconRes = R.drawable.light_mode_24px,
            quickPin = true,
        ),
        SystemSettingEntry(
            id = "sound",
            title = "Sound & Vibration",
            subtitle = "Volume, ringtone & haptics",
            aliases = listOf("sound", "audio", "volume", "ringtone", "vibrate", "haptics"),
            action = Settings.ACTION_SOUND_SETTINGS,
            iconRes = R.drawable.settings_24px,
            quickPin = true,
        ),
        SystemSettingEntry(
            id = "dnd",
            title = "Do Not Disturb",
            subtitle = "Silence notifications & schedules",
            aliases = listOf("dnd", "do not disturb", "silent", "mute", "focus"),
            action = Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS,
            iconRes = R.drawable.notifications_24px,
            quickPin = true,
        ),
        SystemSettingEntry(
            id = "battery",
            title = "Battery",
            subtitle = "Usage, power saving & charging",
            aliases = listOf("battery", "power", "charging", "saver"),
            action = Intent.ACTION_POWER_USAGE_SUMMARY,
            iconRes = R.drawable.battery_full_24px,
            quickPin = true,
        ),
        SystemSettingEntry(
            id = "storage",
            title = "Storage",
            subtitle = "Space, cache & files",
            aliases = listOf("storage", "disk", "space", "memory"),
            action = Settings.ACTION_INTERNAL_STORAGE_SETTINGS,
            iconRes = R.drawable.description_24px,
            quickPin = true,
        ),
        SystemSettingEntry(
            id = "apps",
            title = "Apps",
            subtitle = "Installed apps & permissions",
            aliases = listOf("apps", "applications", "uninstall", "permissions", "manage apps"),
            action = Settings.ACTION_APPLICATION_SETTINGS,
            iconRes = R.drawable.apps_24px,
            quickPin = true,
        ),
        SystemSettingEntry(
            id = "default_apps",
            title = "Default Apps",
            subtitle = "Launcher, browser & assistant",
            aliases = listOf("default apps", "home app", "launcher", "browser", "assistant"),
            action = Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS,
            iconRes = R.drawable.apps_24px,
        ),
        SystemSettingEntry(
            id = "vpn",
            title = "VPN",
            subtitle = "VPN profiles & Tailscale",
            aliases = listOf("vpn", "tailscale", "wireguard", "tunnel"),
            action = Settings.ACTION_VPN_SETTINGS,
            iconRes = R.drawable.lock_24px,
            quickPin = true,
        ),
        SystemSettingEntry(
            id = "nfc",
            title = "NFC & Contactless",
            subtitle = "Tap to pay & NFC",
            aliases = listOf("nfc", "wallet", "tap to pay", "contactless"),
            action = Settings.ACTION_NFC_SETTINGS,
            iconRes = R.drawable.settings_24px,
        ),
        SystemSettingEntry(
            id = "airplane",
            title = "Airplane Mode & Connections",
            subtitle = "Wireless, mobile & SIM",
            aliases = listOf("airplane", "flight mode", "sim", "esim", "roaming", "5g", "mobile data"),
            action = Settings.ACTION_AIRPLANE_MODE_SETTINGS,
            iconRes = R.drawable.flight_24px,
        ),
        SystemSettingEntry(
            id = "location",
            title = "Location",
            subtitle = "GPS & app location access",
            aliases = listOf("location", "gps", "maps"),
            action = Settings.ACTION_LOCATION_SOURCE_SETTINGS,
            iconRes = R.drawable.location_on_24px,
        ),
        SystemSettingEntry(
            id = "notifications",
            title = "Notifications",
            subtitle = "Notification history & channels",
            aliases = listOf("notifications", "alerts", "badges", "notification history"),
            action = Settings.ACTION_APP_NOTIFICATION_SETTINGS,
            iconRes = R.drawable.notifications_24px,
        ),
        SystemSettingEntry(
            id = "notif_listener",
            title = "Notification Access",
            subtitle = "Apps allowed to read notifications",
            aliases = listOf("notification access", "notification listener", "read notifications"),
            action = Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS,
            iconRes = R.drawable.notifications_24px,
        ),
        SystemSettingEntry(
            id = "security",
            title = "Security & Privacy",
            subtitle = "Lock screen, biometrics & encryption",
            aliases = listOf("security", "biometrics", "fingerprint", "face", "lock screen", "pin", "password"),
            action = Settings.ACTION_SECURITY_SETTINGS,
            iconRes = R.drawable.lock_24px,
        ),
        SystemSettingEntry(
            id = "privacy",
            title = "Privacy",
            subtitle = "Permission manager & camera/mic",
            aliases = listOf("privacy", "permissions", "microphone", "camera access"),
            action = Settings.ACTION_PRIVACY_SETTINGS,
            iconRes = R.drawable.lock_24px,
        ),
        SystemSettingEntry(
            id = "cast",
            title = "Cast & Wireless Display",
            subtitle = "Smart View & screen mirroring",
            aliases = listOf("cast", "mirror", "smart view", "chromecast", "tv", "display"),
            action = Settings.ACTION_CAST_SETTINGS,
            iconRes = R.drawable.open_in_new_24px,
        ),
        SystemSettingEntry(
            id = "keyboard",
            title = "Keyboard & Input",
            subtitle = "Gboard, voice typing & autofill",
            aliases = listOf("keyboard", "gboard", "input", "typing", "autofill", "spell"),
            action = Settings.ACTION_INPUT_METHOD_SETTINGS,
            iconRes = R.drawable.keyboard_24px,
        ),
        SystemSettingEntry(
            id = "date",
            title = "Date & Time",
            subtitle = "Timezone, 24-hour & clock",
            aliases = listOf("date", "time", "timezone", "clock", "24h"),
            action = Settings.ACTION_DATE_SETTINGS,
            iconRes = R.drawable.today_20px,
        ),
        SystemSettingEntry(
            id = "language",
            title = "Language & Region",
            subtitle = "System languages & locale",
            aliases = listOf("language", "locale", "region"),
            action = Settings.ACTION_LOCALE_SETTINGS,
            iconRes = R.drawable.settings_24px,
        ),
        SystemSettingEntry(
            id = "accessibility",
            title = "Accessibility",
            subtitle = "Services, gestures & display size",
            aliases = listOf("accessibility", "talkback", "captions", "screen reader"),
            action = Settings.ACTION_ACCESSIBILITY_SETTINGS,
            iconRes = R.drawable.settings_24px,
        ),
        SystemSettingEntry(
            id = "accounts",
            title = "Accounts & Sync",
            subtitle = "Google, work & passkeys",
            aliases = listOf("accounts", "sync", "google account", "passkeys"),
            action = Settings.ACTION_SYNC_SETTINGS,
            iconRes = R.drawable.person_24px,
        ),
        SystemSettingEntry(
            id = "overlay",
            title = "Display Over Other Apps",
            subtitle = "Overlay permissions",
            aliases = listOf("overlay", "appear on top", "draw over", "pip"),
            action = Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            iconRes = R.drawable.settings_24px,
        ),
        SystemSettingEntry(
            id = "usage",
            title = "Usage Data Access",
            subtitle = "Digital wellbeing & app usage",
            aliases = listOf("usage", "wellbeing", "screen time"),
            action = Settings.ACTION_USAGE_ACCESS_SETTINGS,
            iconRes = R.drawable.settings_24px,
        ),
        SystemSettingEntry(
            id = "about",
            title = "About Phone",
            subtitle = "Model, Android version & build",
            aliases = listOf("about", "device info", "android version", "build number", "imei", "model"),
            action = Settings.ACTION_DEVICE_INFO_SETTINGS,
            iconRes = R.drawable.info_24px,
        ),
        SystemSettingEntry(
            id = "data_usage",
            title = "Data Usage & SIM",
            subtitle = "Mobile network & data limit",
            aliases = listOf("data usage", "cellular", "mobile network", "carrier"),
            action = Settings.ACTION_DATA_USAGE_SETTINGS,
            iconRes = R.drawable.settings_24px,
        ),
        SystemSettingEntry(
            id = "night_display",
            title = "Eye Comfort / Night Light",
            subtitle = "Blue light filter & schedule",
            aliases = listOf("night light", "eye comfort", "blue light", "warm"),
            action = Settings.ACTION_NIGHT_DISPLAY_SETTINGS,
            iconRes = R.drawable.dark_mode_24px,
        ),
        SystemSettingEntry(
            id = "all_settings",
            title = "System Settings",
            subtitle = "Open Android Settings",
            aliases = listOf("settings", "system settings", "preferences"),
            action = Settings.ACTION_SETTINGS,
            iconRes = R.drawable.settings_24px,
        ),
    )

    fun quickSettings(): List<SystemSettingEntry> = entries.filter { it.quickPin }

    fun search(query: String): List<SystemSettingEntry> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return quickSettings()
        return entries
            .mapNotNull { entry ->
                val score = ResultScore.from(
                    query = q,
                    primaryFields = listOf(entry.title.lowercase()) + entry.aliases,
                    secondaryFields = listOf(entry.subtitle.lowercase()),
                )
                if (score.score >= 0.8f) entry to score.score else null
            }
            .sortedByDescending { it.second }
            .map { it.first }
    }
}

data class NotificationAlertItem(
    val notification: Notification,
    val appLabel: String,
    val title: String,
    val body: String,
    val otpCode: String?,
)

object NotificationAlertEngine {
    private val otpContextRegex = Regex(
        """\b(otp|code|verification|verify|passcode|pin|2fa|mfa|login|sign[- ]?in|security|confirm|authenticate|one[- ]?time)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val otpDigitsRegex = Regex("""(?<!\d)(\d{4,8})(?!\d)""")
    private val hyphenatedOtpRegex = Regex("""(?<!\d)(\d{3}[-\s]\d{3})(?!\d)""")

    fun extractOtpCode(title: String?, body: String?): String? {
        val combined = listOfNotNull(title, body).joinToString(" ")
        if (combined.isBlank()) return null
        if (!otpContextRegex.containsMatchIn(combined)) return null

        hyphenatedOtpRegex.find(combined)?.let { match ->
            val digits = match.groupValues[1].filter { it.isDigit() }
            if (digits.length == 6) return digits
        }

        // Prefer 6-digit codes first, then 4/5/7/8-digit codes (skip obvious years like 2024..2029)
        val candidates = otpDigitsRegex.findAll(combined)
            .map { it.groupValues[1] }
            .filterNot { it.length == 4 && it.toIntOrNull() in 2020..2035 }
            .toList()
        return candidates.firstOrNull { it.length == 6 } ?: candidates.firstOrNull()
    }

    fun buildItems(
        notifications: List<Notification>,
        context: Context,
        query: String,
    ): List<NotificationAlertItem> {
        val pm = context.packageManager
        val q = query.trim().lowercase()
        val isOtpQuery = q in setOf("otp", "code", "2fa", "pin", "verify")

        return notifications
            .asSequence()
            .filter { !it.isGroupSummary }
            .mapNotNull { notif ->
                val title = notif.title.orEmpty()
                val bigText = notif.extras.getCharSequence(NotificationCompat.EXTRA_BIG_TEXT)?.toString()
                val body = bigText?.takeIf { it.isNotBlank() } ?: notif.text.orEmpty()
                if (title.isBlank() && body.isBlank()) return@mapNotNull null

                val appLabel = try {
                    val info = pm.getApplicationInfo(notif.packageName, 0)
                    pm.getApplicationLabel(info).toString()
                } catch (_: Exception) {
                    notif.packageName.substringAfterLast('.')
                }

                val otp = extractOtpCode(title, body)
                NotificationAlertItem(
                    notification = notif,
                    appLabel = appLabel,
                    title = title.ifBlank { appLabel },
                    body = body,
                    otpCode = otp,
                )
            }
            .filter { item ->
                if (q.isEmpty()) true
                else if (isOtpQuery && item.otpCode != null) true
                else {
                    item.title.contains(q, ignoreCase = true) ||
                        item.body.contains(q, ignoreCase = true) ||
                        item.appLabel.contains(q, ignoreCase = true) ||
                        (item.otpCode != null && item.otpCode.contains(q))
                }
            }
            .sortedWith(
                compareByDescending<NotificationAlertItem> { it.otpCode != null }
                    .thenByDescending { it.notification.postTime }
            )
            .take(15)
            .toList()
    }
}

data class RecentMediaItem(
    val id: Long,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val dateModifiedSec: Long,
    val contentUri: Uri,
    val folderHint: String,
) {
    fun open(context: Context) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, mimeType.ifBlank { "*/*" })
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        if (!context.tryStartActivity(intent)) {
            Toast.makeText(context, R.string.command_dispatch_failed, Toast.LENGTH_SHORT).show()
        }
    }

    fun share(context: Context) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType.ifBlank { "*/*" }
            putExtra(Intent.EXTRA_STREAM, contentUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, name).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.tryStartActivity(chooser)
    }
}

suspend fun loadRecentMediaFiles(context: Context, limit: Int = 14): List<RecentMediaItem> =
    withContext(Dispatchers.IO) {
        val items = mutableListOf<RecentMediaItem>()
        val uri = MediaStore.Files.getContentUri("external")
        val projection = buildList {
            add(MediaStore.Files.FileColumns._ID)
            add(MediaStore.Files.FileColumns.DISPLAY_NAME)
            add(MediaStore.Files.FileColumns.MIME_TYPE)
            add(MediaStore.Files.FileColumns.SIZE)
            add(MediaStore.Files.FileColumns.DATE_MODIFIED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Files.FileColumns.RELATIVE_PATH)
            }
        }.toTypedArray()

        val selection = "${MediaStore.Files.FileColumns.SIZE} > 0 AND (" +
            "${MediaStore.Files.FileColumns.MIME_TYPE} LIKE 'image/%' OR " +
            "${MediaStore.Files.FileColumns.MIME_TYPE} = 'application/pdf' OR " +
            "${MediaStore.Files.FileColumns.MIME_TYPE} LIKE 'application/vnd.%' OR " +
            "${MediaStore.Files.FileColumns.MIME_TYPE} LIKE 'text/%')"

        try {
            context.contentResolver.query(
                uri,
                projection,
                selection,
                null,
                "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC",
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MIME_TYPE)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATE_MODIFIED)
                val relCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Files.FileColumns.RELATIVE_PATH)
                } else -1

                while (cursor.moveToNext() && items.size < limit) {
                    val id = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol) ?: continue
                    val mime = cursor.getString(mimeCol) ?: "*/*"
                    val size = cursor.getLong(sizeCol)
                    val date = cursor.getLong(dateCol)
                    val relPath = if (relCol >= 0) cursor.getString(relCol).orEmpty() else ""
                    val folder = relPath.trimEnd('/').substringAfterLast('/').ifBlank { "Files" }
                    val itemUri = if (mime.startsWith("image/")) {
                        ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                    } else {
                        ContentUris.withAppendedId(uri, id)
                    }
                    items.add(
                        RecentMediaItem(
                            id = id,
                            name = name,
                            mimeType = mime,
                            sizeBytes = size,
                            dateModifiedSec = date,
                            contentUri = itemUri,
                            folderHint = folder,
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
            // Permission not granted yet; UI handles missing permission gracefully
        } catch (_: Exception) {
        }
        items
    }

fun copyToClipboard(context: Context, text: String, silent: Boolean = false) {
    val cm = context.getSystemService<ClipboardManager>() ?: return
    cm.setPrimaryClip(ClipData.newPlainText("launcher", text))
    if (!silent) {
        Toast.makeText(
            context,
            context.getString(R.string.command_copied_value, text),
            Toast.LENGTH_SHORT,
        ).show()
    }
}
