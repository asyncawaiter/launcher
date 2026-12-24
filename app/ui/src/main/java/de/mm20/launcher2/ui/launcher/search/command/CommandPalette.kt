package de.mm20.launcher2.ui.launcher.search.command

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.core.app.NotificationCompat
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import de.mm20.launcher2.ktx.tryStartActivity
import de.mm20.launcher2.notifications.Notification
import de.mm20.launcher2.search.ResultScore
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.search.files.FileClipboard
import de.mm20.launcher2.ui.launcher.search.rank.Certainty
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

enum class DispatchTarget(
    val id: String,
    val label: String,
    val shortLabel: String,
    val unfoldedLabel: String,
    val bangs: List<String>,
    @DrawableRes val iconRes: Int,
    val appPackage: String? = null,
    val tintUnspecified: Boolean = false,
    val isAiTarget: Boolean = false,
) {
    PanesAI(
        id = "panes_ai",
        label = "Panes 3×",
        shortLabel = "3×",
        unfoldedLabel = "3× AI",
        bangs = listOf("ai3", "panes", "p3"),
        iconRes = R.drawable.splitscreen_right_20px,
        isAiTarget = true,
    ),
    Google(
        id = "google",
        label = "Google",
        shortLabel = "Google",
        unfoldedLabel = "Google",
        bangs = listOf("g", "google"),
        iconRes = R.drawable.ic_google_g_20dp,
        tintUnspecified = true,
    ),
    Gemini(
        id = "gemini",
        label = "Gemini",
        shortLabel = "Gemini",
        unfoldedLabel = "Gemini",
        bangs = listOf("gem", "gemini"),
        iconRes = R.drawable.ic_gemini_voice_20dp,
        appPackage = "com.google.android.apps.bard",
        isAiTarget = true,
    ),
    Claude(
        id = "claude",
        label = "Claude",
        shortLabel = "Claude",
        unfoldedLabel = "Claude",
        bangs = listOf("cl", "claude"),
        iconRes = R.drawable.auto_awesome_20dp,
        appPackage = "com.anthropic.claude",
        isAiTarget = true,
    ),
    ChatGPT(
        id = "chatgpt",
        label = "ChatGPT",
        shortLabel = "GPT",
        unfoldedLabel = "ChatGPT",
        bangs = listOf("gpt", "ai", "chatgpt"),
        iconRes = R.drawable.bolt_24px,
        appPackage = "com.openai.chatgpt",
        isAiTarget = true,
    ),
    Maps(
        id = "maps",
        label = "Maps",
        shortLabel = "Maps",
        unfoldedLabel = "Maps",
        bangs = listOf("m", "map", "maps"),
        iconRes = R.drawable.location_on_20px,
        appPackage = "com.google.android.apps.maps",
    ),
    YouTube(
        id = "youtube",
        label = "YouTube",
        shortLabel = "YT",
        unfoldedLabel = "YouTube",
        bangs = listOf("yt", "youtube"),
        iconRes = R.drawable.play_circle_24px,
        appPackage = "com.google.android.youtube",
    ),
    PlayStore(
        id = "play",
        label = "Play Store",
        shortLabel = "Play",
        unfoldedLabel = "Play",
        bangs = listOf("ps", "play"),
        iconRes = R.drawable.shopping_bag_24px,
        appPackage = "com.android.vending",
    ),
    GitHub(
        id = "github",
        label = "GitHub",
        shortLabel = "GitHub",
        unfoldedLabel = "GitHub",
        bangs = listOf("gh", "github"),
        iconRes = R.drawable.code_24px,
        appPackage = "com.github.android",
    ),
    Amazon(
        id = "amazon",
        label = "Amazon",
        shortLabel = "Amazon",
        unfoldedLabel = "Amazon",
        bangs = listOf("amz", "amazon"),
        iconRes = R.drawable.shopping_bag_24px,
        appPackage = "com.amazon.mShop.android.shopping",
    ),
    Reddit(
        id = "reddit",
        label = "Reddit",
        shortLabel = "Reddit",
        unfoldedLabel = "Reddit",
        bangs = listOf("r", "rd", "reddit"),
        iconRes = R.drawable.public_20px,
        appPackage = "com.reddit.frontpage",
    );

    companion object {
        val coverDefaults: List<DispatchTarget> = listOf(
            Google, Gemini, Claude, Maps, YouTube, PlayStore
        )

        val unfoldedDefaults: List<DispatchTarget> = listOf(
            Google, Gemini, Claude, ChatGPT, Maps, YouTube, PlayStore, GitHub
        )

        val unfoldedPanesDefaults: List<DispatchTarget> = listOf(
            PanesAI, Google, Gemini, Claude, ChatGPT, Maps, YouTube, PlayStore
        )

        fun byId(id: String): DispatchTarget? = entries.firstOrNull { it.id == id }

        fun resolveForDeck(
            customIds: List<String>,
            isUnfolded: Boolean,
            panesInstalled: Boolean,
        ): List<DispatchTarget> {
            val maxSlots = if (isUnfolded) 8 else 6
            if (customIds.isNotEmpty()) {
                val resolved = customIds
                    .mapNotNull { byId(it) }
                    .filter { it != PanesAI || panesInstalled }
                    .distinct()
                    .take(maxSlots)
                if (resolved.isNotEmpty()) return resolved
            }
            return when {
                isUnfolded && panesInstalled -> unfoldedPanesDefaults
                isUnfolded -> unfoldedDefaults
                else -> coverDefaults
            }
        }

        fun byBang(token: String): DispatchTarget? {
            val lower = token.lowercase()
            return entries.firstOrNull { lower in it.bangs }
        }
    }
}

fun isPanesInstalled(context: Context): Boolean = PanesBridge.isInstalled(context)

fun dispatchQueryToTarget(context: Context, target: DispatchTarget, rawQuery: String) {
    val query = rawQuery.trim()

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

    if (query.isEmpty()) {
        val pkg = when (target) {
            DispatchTarget.PanesAI -> PanesBridge.PackageName
            DispatchTarget.Google -> "com.google.android.googlequicksearchbox"
            else -> target.appPackage
        }
        val fallbackUrl = when (target) {
            DispatchTarget.PanesAI -> "https://gemini.google.com/app"
            DispatchTarget.Google -> "https://www.google.com"
            DispatchTarget.Gemini -> "https://gemini.google.com/app"
            DispatchTarget.Claude -> "https://claude.ai/new"
            DispatchTarget.ChatGPT -> "https://chatgpt.com/"
            DispatchTarget.Maps -> "https://maps.google.com/"
            DispatchTarget.YouTube -> "https://www.youtube.com/"
            DispatchTarget.PlayStore -> "https://play.google.com/store"
            DispatchTarget.GitHub -> "https://github.com/"
            DispatchTarget.Amazon -> "https://www.amazon.com/"
            DispatchTarget.Reddit -> "https://www.reddit.com/"
        }
        val launch = pkg?.let { context.packageManager.getLaunchIntentForPackage(it) }
        val opened = tryIntents(launch, Intent(Intent.ACTION_VIEW, fallbackUrl.toUri()))
        if (!opened) {
            Toast.makeText(context, R.string.command_dispatch_failed, Toast.LENGTH_SHORT).show()
        }
        return
    }
    val encoded = URLEncoder.encode(query, "UTF-8")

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
        DispatchTarget.PanesAI -> {
            if (PanesBridge.isInstalled(context)) {
                // A version of Panes that cannot take the query still opens: leave it on the
                // clipboard so it is one paste away.
                copyToClipboard(context, query, silent = true)
                PanesBridge.launchRecipe(context, PanesBridge.AiCompare, query)
            } else {
                sendTextToPackage(
                    pkg = "com.google.android.apps.bard",
                    fallbackUrl = "https://gemini.google.com/app",
                )
            }
        }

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

    data class OpenUrl(
        val display: String,
        val address: String,
    ) : ParsedCommand {
        override val badge: String = "Link"
        override val title: String = "Open $display"
        override val subtitle: String = "Open link"
        override val iconRes: Int = R.drawable.open_in_browser_24px

        override fun execute(context: Context) {
            val intent = Intent(Intent.ACTION_VIEW, address.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (!context.tryStartActivity(intent)) {
                Toast.makeText(context, R.string.command_dispatch_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    data class OpenPanesRecipe(
        val recipe: PanesRecipe,
    ) : ParsedCommand {
        override val badge: String = "Panes"
        override val title: String = recipe.title
        override val subtitle: String = "Open in Panes"
        override val iconRes: Int = R.drawable.splitscreen_right_20px

        override fun execute(context: Context) {
            if (!PanesBridge.launchRecipe(context, recipe)) {
                Toast.makeText(context, R.string.command_dispatch_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }
}

data class CommandMatch(
    val command: ParsedCommand,
    val certainty: Certainty,
)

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

    /**
     * Reads [rawQuery] as a command. A leading `!` makes it [Certainty.Explicit], so it always
     * wins; without it the command is a bare bang that an app or contact can still outrank.
     */
    fun match(rawQuery: String): CommandMatch? {
        val trimmed = rawQuery.trim()
        val explicit = trimmed.startsWith("!")
        val command = parse(if (explicit) trimmed.drop(1) else trimmed) ?: return null
        return CommandMatch(command, if (explicit) Certainty.Explicit else Certainty.Bare)
    }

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

/** Where an alert came from, which decides what can still be done with it. */
enum class AlertSource {
    /** A notification that is on screen right now. */
    Active,

    /** A code read from the SMS inbox. */
    Sms,

    /** A notification from the last 48 hours that has since been dismissed. */
    Recent,
}

/**
 * One row of the Alerts lens.
 *
 * @param key unique among alerts, and stable for as long as the alert exists.
 * @param notification the live notification, for [AlertSource.Active] only.
 */
data class NotificationAlertItem(
    val key: String,
    val packageName: String,
    val appLabel: String,
    val title: String,
    val body: String,
    val otpCode: String?,
    val postTime: Long,
    val source: AlertSource = AlertSource.Active,
    val notification: Notification? = null,
) {
    val canReply: Boolean get() = notification?.replyAction != null
    val isClearable: Boolean get() = notification?.isClearable == true
}

object NotificationAlertEngine {
    private val otpContextRegex = Regex(
        """\b(otp|code|verification|verify|passcode|pin|2fa|mfa|login|sign[- ]?in|security|confirm|authenticate|one[- ]?time)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val strongOtpContextRegex = Regex(
        """\b(otp|verification\s+code|verify\s+your|one[- ]?time|2fa|mfa|security\s+code|login\s+code|sign[- ]?in\s+code|passcode)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val calendarInviteRegex = Regex(
        """\b(updated\s+invitation|invitation:|accepted:|declined:|canceled\s+event|cancelled\s+event)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val otpDigitsRegex = Regex("""(?<!\d)(\d{4,8})(?!\d)""")
    private val hyphenatedOtpRegex = Regex("""(?<!\d)(\d{3}[-\s]\d{3})(?!\d)""")

    fun extractOtpCode(title: String?, body: String?): String? {
        val combined = listOfNotNull(title, body).joinToString(" ")
        if (combined.isBlank()) return null

        val contextMatches = otpContextRegex.findAll(combined).toList()
        if (contextMatches.isEmpty()) return null

        // Calendar invite notifications frequently include a dial-in phone PIN (e.g. "PIN: 541897#").
        // Skip calendar invites unless they explicitly contain a strong verification phrase.
        if (calendarInviteRegex.containsMatchIn(combined) && !strongOtpContextRegex.containsMatchIn(combined)) {
            return null
        }

        val countryCodeBeforeRegex = Regex("""\+\d{1,3}[\s-]?$""")

        fun isLikelyPhoneChunk(range: IntRange): Boolean {
            val prev = combined.getOrNull(range.first - 1)
            val next = combined.getOrNull(range.last + 1)
            val afterNext = combined.getOrNull(range.last + 2)
            if (prev == '+' || prev == '(') return true
            // Continuing phone segment like "415-555-0199" (matched "415-555" followed by "-0")
            if (next == '-' && afterNext?.isDigit() == true) return true
            // Trailing 4-digit phone suffix like "555-0199"
            if (prev == '-' && combined.getOrNull(range.first - 2)?.isDigit() == true) return true
            val before = combined.substring((range.first - 14).coerceAtLeast(0), range.first)
            if (countryCodeBeforeRegex.containsMatchIn(before)) return true
            if (before.contains("tel:", ignoreCase = true) || before.contains("dial", ignoreCase = true)) return true
            return false
        }

        fun distanceToKeyword(range: IntRange): Int {
            return contextMatches.minOf { kw ->
                when {
                    range.first >= kw.range.last -> range.first - kw.range.last
                    kw.range.first >= range.last -> kw.range.first - range.last
                    else -> 0
                }
            }
        }

        data class Candidate(val digits: String, val distance: Int)

        val candidates = mutableListOf<Candidate>()
        hyphenatedOtpRegex.findAll(combined).forEach { match ->
            val range = match.groups[1]?.range ?: return@forEach
            if (isLikelyPhoneChunk(range)) return@forEach
            val digits = match.groupValues[1].filter { it.isDigit() }
            if (digits.length == 6) {
                candidates += Candidate(digits, distanceToKeyword(range))
            }
        }
        otpDigitsRegex.findAll(combined).forEach { match ->
            val range = match.groups[1]?.range ?: return@forEach
            if (isLikelyPhoneChunk(range)) return@forEach
            val digits = match.groupValues[1]
            if (digits.length == 4 && digits.toIntOrNull() in 2020..2035) return@forEach
            candidates += Candidate(digits, distanceToKeyword(range))
        }

        if (candidates.isEmpty()) return null
        // Prefer candidates nearest the OTP keyword, with 6-digit codes winning close ties.
        return candidates
            .minWithOrNull(
                compareBy<Candidate> { it.distance / 24 }
                    .thenByDescending { it.digits.length == 6 }
                    .thenBy { it.distance }
            )
            ?.digits
    }

    private val appLabelCache = java.util.concurrent.ConcurrentHashMap<String, String>()

    fun buildItems(
        notifications: List<Notification>,
        context: Context,
        query: String,
    ): List<NotificationAlertItem> {
        return filterItems(buildAllItems(notifications, context), query)
    }

    fun buildAllItems(
        notifications: List<Notification>,
        context: Context,
    ): List<NotificationAlertItem> {
        val pm = context.packageManager

        return notifications
            .asSequence()
            .filter { !it.isGroupSummary }
            .mapNotNull { notif ->
                val title = notif.title.orEmpty()
                val bigText = notif.extras.getCharSequence(NotificationCompat.EXTRA_BIG_TEXT)?.toString()
                val body = bigText?.takeIf { it.isNotBlank() } ?: notif.text.orEmpty()
                if (title.isBlank() && body.isBlank()) return@mapNotNull null

                val appLabel = appLabelCache.getOrPut(notif.packageName) {
                    try {
                        val info = pm.getApplicationInfo(notif.packageName, 0)
                        pm.getApplicationLabel(info).toString()
                    } catch (_: Exception) {
                        notif.packageName.substringAfterLast('.')
                    }
                }

                val otp = extractOtpCode(title, body)
                NotificationAlertItem(
                    key = notif.key,
                    packageName = notif.packageName,
                    appLabel = appLabel,
                    title = title.ifBlank { appLabel },
                    body = body,
                    otpCode = otp,
                    postTime = notif.postTime,
                    notification = notif,
                )
            }
            .sortedWith(
                compareByDescending<NotificationAlertItem> { it.otpCode != null }
                    .thenByDescending { it.postTime }
            )
            .toList()
    }

    fun filterItems(
        items: List<NotificationAlertItem>,
        query: String,
    ): List<NotificationAlertItem> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return items.take(MaxAlerts)
        val isOtpQuery = q in setOf("otp", "code", "2fa", "pin", "verify")
        return items
            .asSequence()
            .filter { item ->
                if (isOtpQuery && item.otpCode != null) true
                else {
                    item.title.contains(q, ignoreCase = true) ||
                        item.body.contains(q, ignoreCase = true) ||
                        item.appLabel.contains(q, ignoreCase = true) ||
                        (item.otpCode != null && item.otpCode.contains(q))
                }
            }
            .take(MaxAlerts)
            .toList()
    }

    /** Enough for every active notification and a useful stretch of history. */
    private const val MaxAlerts = 60
}

enum class RecentMediaKind {
    Screenshot,
    Image,
    File,
}

internal fun classifyRecentMedia(
    mimeType: String,
    name: String,
    folderHint: String,
    filePath: String? = null,
): RecentMediaKind {
    if (!mimeType.startsWith("image/")) return RecentMediaKind.File
    val isShot = folderHint.contains("screenshot", ignoreCase = true) ||
        name.startsWith("Screenshot", ignoreCase = true) ||
        filePath?.contains("/screenshots/", ignoreCase = true) == true
    return if (isShot) RecentMediaKind.Screenshot else RecentMediaKind.Image
}

data class RecentMediaItem(
    val id: Long,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val dateModifiedSec: Long,
    val contentUri: Uri,
    val folderHint: String,
    /** Where the file is on disk, when it is a file the launcher can read there. */
    val filePath: String? = null,
) {
    val kind: RecentMediaKind
        get() = classifyRecentMedia(mimeType, name, folderHint, filePath)

    val isImage: Boolean get() = mimeType.startsWith("image/")

    val isScreenshot: Boolean
        get() = kind == RecentMediaKind.Screenshot

    fun open(context: Context) {
        val resolvedType = mimeType.ifBlank { "*/*" }
        val fileUri = FileClipboard.providerUriOrNull(context, filePath)
        val candidates = buildList {
            // Try the MediaStore URI first so Gallery keeps album swipe-through, then fall back to
            // our own FileProvider URI when MediaStore rejects cross-app read grants (e.g. scoped
            // WhatsApp media paths).
            add(contentUri to resolvedType)
            if (fileUri != null) {
                add(fileUri to resolvedType)
                if (isImage && resolvedType != "image/*") add(fileUri to "image/*")
            }
            if (isImage && resolvedType != "image/*") add(contentUri to "image/*")
        }
        for ((uri, type) in candidates) {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, type)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            if (context.tryStartActivity(intent)) return
        }
        // If the underlying file vanished since the last index refresh, drop the stale tile.
        if (filePath != null && !java.io.File(filePath).isFile) {
            de.mm20.launcher2.ui.launcher.search.files.LocalFileIndex.remove(id)
            de.mm20.launcher2.ui.launcher.search.files.LocalFileIndex.refresh(context, force = true)
        }
        Toast.makeText(context, R.string.command_dispatch_failed, Toast.LENGTH_SHORT).show()
    }

    fun share(context: Context) {
        val shareUri = FileClipboard.shareableUri(context, filePath, contentUri)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType.ifBlank { "*/*" }
            putExtra(Intent.EXTRA_STREAM, shareUri)
            clipData = ClipData.newRawUri(name, shareUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, name).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.tryStartActivity(chooser)
    }

    /**
     * Puts the file itself on the clipboard, ready to paste into a chat or a keyboard.
     *
     * @return false if it could not be copied, which the user has then been told.
     */
    fun copy(context: Context): Boolean = FileClipboard.copyAndReport(context, name, filePath, contentUri)
}

private var activeCopyToast: java.lang.ref.WeakReference<Toast>? = null

fun copyToClipboard(context: Context, text: String, silent: Boolean = false) {
    val cm = context.getSystemService<ClipboardManager>() ?: return
    cm.setPrimaryClip(ClipData.newPlainText("launcher", text))
    if (!silent) {
        activeCopyToast?.get()?.cancel()
        val toast = Toast.makeText(
            context,
            context.getString(R.string.command_copied_value, text),
            Toast.LENGTH_SHORT,
        )
        activeCopyToast = java.lang.ref.WeakReference(toast)
        toast.show()
    }
}

data class TimezoneResult(
    val sourceLabel: String,
    val sourceTimeFormatted: String,
    val targetLabel: String,
    val targetTimeFormatted: String,
    val dayShiftLabel: String,
    val offsetDeltaLabel: String,
    val copyText: String,
)

object TimezoneEngine {
    private val zoneAliases: Map<String, Pair<String, String>> = mapOf(
        // Fixed-offset abbreviations (honor exact standard/daylight offset)
        "utc" to ("UTC" to "UTC"),
        "gmt" to ("UTC" to "GMT"),
        "ist" to ("Asia/Kolkata" to "IST"),
        "pst" to ("UTC-08:00" to "PST"),
        "pdt" to ("UTC-07:00" to "PDT"),
        "pt" to ("America/Los_Angeles" to "PT"),
        "est" to ("UTC-05:00" to "EST"),
        "edt" to ("UTC-04:00" to "EDT"),
        "et" to ("America/New_York" to "ET"),
        "cst" to ("UTC-06:00" to "CST"),
        "cdt" to ("UTC-05:00" to "CDT"),
        "ct" to ("America/Chicago" to "CT"),
        "mst" to ("UTC-07:00" to "MST"),
        "mdt" to ("UTC-06:00" to "MDT"),
        "mt" to ("America/Denver" to "MT"),
        "bst" to ("UTC+01:00" to "BST"),
        "cet" to ("UTC+01:00" to "CET"),
        "cest" to ("UTC+02:00" to "CEST"),
        "eet" to ("UTC+02:00" to "EET"),
        "gst" to ("Asia/Dubai" to "GST"),
        "sgt" to ("Asia/Singapore" to "SGT"),
        "hkt" to ("Asia/Hong_Kong" to "HKT"),
        "jst" to ("Asia/Tokyo" to "JST"),
        "kst" to ("Asia/Seoul" to "KST"),
        "aest" to ("UTC+10:00" to "AEST"),
        "aedt" to ("UTC+11:00" to "AEDT"),
        "nzst" to ("UTC+12:00" to "NZST"),
        "nzdt" to ("UTC+13:00" to "NZDT"),
        "z" to ("UTC" to "UTC"),
        "zulu" to ("UTC" to "UTC"),
        "wet" to ("UTC" to "WET"),
        "west" to ("UTC+01:00" to "WEST"),
        "eest" to ("UTC+03:00" to "EEST"),
        "msk" to ("Europe/Moscow" to "MSK"),
        "pkt" to ("Asia/Karachi" to "PKT"),
        "npt" to ("Asia/Kathmandu" to "NPT"),
        "ict" to ("Asia/Bangkok" to "ICT"),
        "wib" to ("Asia/Jakarta" to "WIB"),
        "pht" to ("Asia/Manila" to "PHT"),
        "awst" to ("Australia/Perth" to "AWST"),
        "acst" to ("UTC+09:30" to "ACST"),
        "hst" to ("Pacific/Honolulu" to "HST"),
        "akst" to ("UTC-09:00" to "AKST"),
        "akdt" to ("UTC-08:00" to "AKDT"),
        "ast" to ("UTC-04:00" to "AST"),
        "brt" to ("America/Sao_Paulo" to "BRT"),
        "art" to ("America/Argentina/Buenos_Aires" to "ART"),
        "wat" to ("Africa/Lagos" to "WAT"),
        "cat" to ("Africa/Maputo" to "CAT"),
        "eat" to ("Africa/Nairobi" to "EAT"),
        "sast" to ("Africa/Johannesburg" to "SAST"),
        // Major cities & airport codes
        "mumbai" to ("Asia/Kolkata" to "Mumbai"),
        "bom" to ("Asia/Kolkata" to "Mumbai"),
        "delhi" to ("Asia/Kolkata" to "Delhi"),
        "bangalore" to ("Asia/Kolkata" to "Bengaluru"),
        "bengaluru" to ("Asia/Kolkata" to "Bengaluru"),
        "blr" to ("Asia/Kolkata" to "Bengaluru"),
        "india" to ("Asia/Kolkata" to "India"),
        "new delhi" to ("Asia/Kolkata" to "New Delhi"),
        "del" to ("Asia/Kolkata" to "Delhi"),
        "hyderabad" to ("Asia/Kolkata" to "Hyderabad"),
        "hyd" to ("Asia/Kolkata" to "Hyderabad"),
        "chennai" to ("Asia/Kolkata" to "Chennai"),
        "pune" to ("Asia/Kolkata" to "Pune"),
        "ahmedabad" to ("Asia/Kolkata" to "Ahmedabad"),
        "gurgaon" to ("Asia/Kolkata" to "Gurgaon"),
        "noida" to ("Asia/Kolkata" to "Noida"),
        "jaipur" to ("Asia/Kolkata" to "Jaipur"),
        "kochi" to ("Asia/Kolkata" to "Kochi"),
        "goa" to ("Asia/Kolkata" to "Goa"),
        "karachi" to ("Asia/Karachi" to "Karachi"),
        "lahore" to ("Asia/Karachi" to "Lahore"),
        "islamabad" to ("Asia/Karachi" to "Islamabad"),
        "pakistan" to ("Asia/Karachi" to "Pakistan"),
        "dhaka" to ("Asia/Dhaka" to "Dhaka"),
        "colombo" to ("Asia/Colombo" to "Colombo"),
        "kathmandu" to ("Asia/Kathmandu" to "Kathmandu"),
        "nepal" to ("Asia/Kathmandu" to "Nepal"),
        "sf" to ("America/Los_Angeles" to "San Francisco"),
        "sfo" to ("America/Los_Angeles" to "San Francisco"),
        "san francisco" to ("America/Los_Angeles" to "San Francisco"),
        "la" to ("America/Los_Angeles" to "Los Angeles"),
        "los angeles" to ("America/Los_Angeles" to "Los Angeles"),
        "seattle" to ("America/Los_Angeles" to "Seattle"),
        "sea" to ("America/Los_Angeles" to "Seattle"),
        "san diego" to ("America/Los_Angeles" to "San Diego"),
        "san jose" to ("America/Los_Angeles" to "San Jose"),
        "bay area" to ("America/Los_Angeles" to "Bay Area"),
        "silicon valley" to ("America/Los_Angeles" to "Silicon Valley"),
        "california" to ("America/Los_Angeles" to "California"),
        "portland" to ("America/Los_Angeles" to "Portland"),
        "las vegas" to ("America/Los_Angeles" to "Las Vegas"),
        "vegas" to ("America/Los_Angeles" to "Las Vegas"),
        "lax" to ("America/Los_Angeles" to "Los Angeles"),
        "vancouver" to ("America/Vancouver" to "Vancouver"),
        "nyc" to ("America/New_York" to "New York"),
        "ny" to ("America/New_York" to "New York"),
        "new york" to ("America/New_York" to "New York"),
        "boston" to ("America/New_York" to "Boston"),
        "miami" to ("America/New_York" to "Miami"),
        "jfk" to ("America/New_York" to "New York"),
        "washington" to ("America/New_York" to "Washington"),
        "dc" to ("America/New_York" to "Washington"),
        "atlanta" to ("America/New_York" to "Atlanta"),
        "philadelphia" to ("America/New_York" to "Philadelphia"),
        "detroit" to ("America/Detroit" to "Detroit"),
        "montreal" to ("America/Toronto" to "Montreal"),
        "ottawa" to ("America/Toronto" to "Ottawa"),
        "houston" to ("America/Chicago" to "Houston"),
        "minneapolis" to ("America/Chicago" to "Minneapolis"),
        "texas" to ("America/Chicago" to "Texas"),
        "calgary" to ("America/Edmonton" to "Calgary"),
        "salt lake city" to ("America/Denver" to "Salt Lake City"),
        "anchorage" to ("America/Anchorage" to "Anchorage"),
        "hawaii" to ("Pacific/Honolulu" to "Hawaii"),
        "toronto" to ("America/Toronto" to "Toronto"),
        "tor" to ("America/Toronto" to "Toronto"),
        "chicago" to ("America/Chicago" to "Chicago"),
        "chi" to ("America/Chicago" to "Chicago"),
        "austin" to ("America/Chicago" to "Austin"),
        "dallas" to ("America/Chicago" to "Dallas"),
        "denver" to ("America/Denver" to "Denver"),
        "phoenix" to ("America/Phoenix" to "Phoenix"),
        "london" to ("Europe/London" to "London"),
        "lon" to ("Europe/London" to "London"),
        "uk" to ("Europe/London" to "London"),
        "dublin" to ("Europe/Dublin" to "Dublin"),
        "lisbon" to ("Europe/Lisbon" to "Lisbon"),
        "paris" to ("Europe/Paris" to "Paris"),
        "berlin" to ("Europe/Berlin" to "Berlin"),
        "amsterdam" to ("Europe/Amsterdam" to "Amsterdam"),
        "zurich" to ("Europe/Zurich" to "Zurich"),
        "madrid" to ("Europe/Madrid" to "Madrid"),
        "rome" to ("Europe/Rome" to "Rome"),
        "warsaw" to ("Europe/Warsaw" to "Warsaw"),
        "lhr" to ("Europe/London" to "London"),
        "england" to ("Europe/London" to "England"),
        "manchester" to ("Europe/London" to "Manchester"),
        "edinburgh" to ("Europe/London" to "Edinburgh"),
        "france" to ("Europe/Paris" to "France"),
        "cdg" to ("Europe/Paris" to "Paris"),
        "germany" to ("Europe/Berlin" to "Germany"),
        "munich" to ("Europe/Berlin" to "Munich"),
        "frankfurt" to ("Europe/Berlin" to "Frankfurt"),
        "hamburg" to ("Europe/Berlin" to "Hamburg"),
        "milan" to ("Europe/Rome" to "Milan"),
        "italy" to ("Europe/Rome" to "Italy"),
        "barcelona" to ("Europe/Madrid" to "Barcelona"),
        "spain" to ("Europe/Madrid" to "Spain"),
        "geneva" to ("Europe/Zurich" to "Geneva"),
        "brussels" to ("Europe/Brussels" to "Brussels"),
        "vienna" to ("Europe/Vienna" to "Vienna"),
        "prague" to ("Europe/Prague" to "Prague"),
        "budapest" to ("Europe/Budapest" to "Budapest"),
        "stockholm" to ("Europe/Stockholm" to "Stockholm"),
        "oslo" to ("Europe/Oslo" to "Oslo"),
        "copenhagen" to ("Europe/Copenhagen" to "Copenhagen"),
        "helsinki" to ("Europe/Helsinki" to "Helsinki"),
        "athens" to ("Europe/Athens" to "Athens"),
        "istanbul" to ("Europe/Istanbul" to "Istanbul"),
        "moscow" to ("Europe/Moscow" to "Moscow"),
        "kyiv" to ("Europe/Kyiv" to "Kyiv"),
        "kiev" to ("Europe/Kyiv" to "Kyiv"),
        "reykjavik" to ("Atlantic/Reykjavik" to "Reykjavik"),
        "dubai" to ("Asia/Dubai" to "Dubai"),
        "dxb" to ("Asia/Dubai" to "Dubai"),
        "doha" to ("Asia/Qatar" to "Doha"),
        "riyadh" to ("Asia/Riyadh" to "Riyadh"),
        "tel aviv" to ("Asia/Jerusalem" to "Tel Aviv"),
        "abu dhabi" to ("Asia/Dubai" to "Abu Dhabi"),
        "uae" to ("Asia/Dubai" to "UAE"),
        "muscat" to ("Asia/Muscat" to "Muscat"),
        "kuwait" to ("Asia/Kuwait" to "Kuwait"),
        "bahrain" to ("Asia/Bahrain" to "Bahrain"),
        "jeddah" to ("Asia/Riyadh" to "Jeddah"),
        "tehran" to ("Asia/Tehran" to "Tehran"),
        "tashkent" to ("Asia/Tashkent" to "Tashkent"),
        "almaty" to ("Asia/Almaty" to "Almaty"),
        "kuala lumpur" to ("Asia/Kuala_Lumpur" to "Kuala Lumpur"),
        "kl" to ("Asia/Kuala_Lumpur" to "Kuala Lumpur"),
        "manila" to ("Asia/Manila" to "Manila"),
        "hanoi" to ("Asia/Ho_Chi_Minh" to "Hanoi"),
        "saigon" to ("Asia/Ho_Chi_Minh" to "Ho Chi Minh City"),
        "ho chi minh" to ("Asia/Ho_Chi_Minh" to "Ho Chi Minh City"),
        "shenzhen" to ("Asia/Shanghai" to "Shenzhen"),
        "china" to ("Asia/Shanghai" to "China"),
        "osaka" to ("Asia/Tokyo" to "Osaka"),
        "japan" to ("Asia/Tokyo" to "Japan"),
        "korea" to ("Asia/Seoul" to "Korea"),
        "singapore" to ("Asia/Singapore" to "Singapore"),
        "sgp" to ("Asia/Singapore" to "Singapore"),
        "hong kong" to ("Asia/Hong_Kong" to "Hong Kong"),
        "hk" to ("Asia/Hong_Kong" to "Hong Kong"),
        "shanghai" to ("Asia/Shanghai" to "Shanghai"),
        "beijing" to ("Asia/Shanghai" to "Beijing"),
        "taipei" to ("Asia/Taipei" to "Taipei"),
        "bangkok" to ("Asia/Bangkok" to "Bangkok"),
        "jakarta" to ("Asia/Jakarta" to "Jakarta"),
        "tokyo" to ("Asia/Tokyo" to "Tokyo"),
        "seoul" to ("Asia/Seoul" to "Seoul"),
        "sydney" to ("Australia/Sydney" to "Sydney"),
        "syd" to ("Australia/Sydney" to "Sydney"),
        "melbourne" to ("Australia/Melbourne" to "Melbourne"),
        "auckland" to ("Pacific/Auckland" to "Auckland"),
        "brisbane" to ("Australia/Brisbane" to "Brisbane"),
        "perth" to ("Australia/Perth" to "Perth"),
        "adelaide" to ("Australia/Adelaide" to "Adelaide"),
        "wellington" to ("Pacific/Auckland" to "Wellington"),
        "new zealand" to ("Pacific/Auckland" to "New Zealand"),
        "rio" to ("America/Sao_Paulo" to "Rio de Janeiro"),
        "brazil" to ("America/Sao_Paulo" to "Brazil"),
        "buenos aires" to ("America/Argentina/Buenos_Aires" to "Buenos Aires"),
        "santiago" to ("America/Santiago" to "Santiago"),
        "bogota" to ("America/Bogota" to "Bogotá"),
        "lima" to ("America/Lima" to "Lima"),
        "lagos" to ("Africa/Lagos" to "Lagos"),
        "nairobi" to ("Africa/Nairobi" to "Nairobi"),
        "accra" to ("Africa/Accra" to "Accra"),
        "casablanca" to ("Africa/Casablanca" to "Casablanca"),
        "cape town" to ("Africa/Johannesburg" to "Cape Town"),
        "addis ababa" to ("Africa/Addis_Ababa" to "Addis Ababa"),
        "sao paulo" to ("America/Sao_Paulo" to "São Paulo"),
        "mexico city" to ("America/Mexico_City" to "Mexico City"),
        "honolulu" to ("Pacific/Honolulu" to "Honolulu"),
        "cairo" to ("Africa/Cairo" to "Cairo"),
        "johannesburg" to ("Africa/Johannesburg" to "Johannesburg"),
    )

    // "time in london", "now in tokyo", "time nyc", "what time is it in sf"
    private val currentTimeRegex = Regex(
        """^(?:what(?:'s|\s+is)?\s+(?:the\s+)?)?(?:time|now)(?:\s+is\s+it)?(?:\s+in)?\s+([a-z][a-z\s]{0,24})$""",
        RegexOption.IGNORE_CASE,
    )

    // "3pm pst in ist", "10:30 am est to sgt", "14:00 utc in london", "3pm in ist"
    private val convertTimeRegex = Regex(
        """^(\d{1,2})(?::(\d{2}))?(?:\s*(am|pm)\b)?\s+(?:([a-z][a-z\s]{0,18}?)\s+)?(?:in|to|->)\s+([a-z][a-z\s]{1,20})$""",
        RegexOption.IGNORE_CASE,
    )

    // "pst to ist", "nyc in mumbai"
    private val zoneToZoneRegex = Regex(
        """^([a-z][a-z\s]{1,18}?)\s+(?:in|to|->)\s+([a-z][a-z\s]{1,18})$""",
        RegexOption.IGNORE_CASE,
    )

    private val timeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
    private val dateFmt = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)

    /**
     * Every city the platform has a zone for, by its name: "kolkata", "addis ababa". Read once, on
     * the first query the hand-picked names above do not cover.
     */
    private val platformCities: Map<String, String> by lazy {
        buildMap {
            for (id in ZoneId.getAvailableZoneIds()) {
                if (!id.contains('/') || id.startsWith("Etc/") || id.startsWith("SystemV/")) continue
                putIfAbsent(id.substringAfterLast('/').replace('_', ' ').lowercase(), id)
            }
        }
    }

    /** Zone id and name of every place there is a zone for, the hand-picked names first. */
    val places: List<Pair<String, String>> by lazy {
        val picked = zoneAliases.values.filter { '/' in it.first }
        val others = platformCities.values.map { it to it.substringAfterLast('/').replace('_', ' ') }.sortedBy { it.second }
        (picked + others).distinctBy { it.second }
    }

    /** The place [name] stands for, by any of the names a query can use: "nyc", "bombay", "ist". */
    fun placeNamed(name: String): Pair<String, String>? =
        zoneAliases[name.trim().lowercase()]?.takeIf { '/' in it.first }

    private fun resolveZone(token: String, localZone: ZoneId): Pair<ZoneId, String>? {
        val clean = token.trim().lowercase().replace(Regex("\\s+"), " ")
        if (clean == "local" || clean == "home" || clean == "here") {
            return localZone to "Local"
        }
        val (zoneId, label) = zoneAliases[clean]
            ?: platformCities[clean]?.let { id -> id to id.substringAfterLast('/').replace('_', ' ') }
            ?: return null
        return try {
            ZoneId.of(zoneId) to label
        } catch (_: Exception) {
            null
        }
    }

    /**
     * @param now the moment "now" refers to, and the day a bare time such as `3pm` falls on.
     * @param localZone the zone of a time written without one.
     */
    fun parse(
        rawQuery: String,
        now: Instant = Instant.now(),
        localZone: ZoneId = ZoneId.systemDefault(),
    ): TimezoneResult? {
        val trimmed = rawQuery.trim().trimEnd('?').trim()
        if (trimmed.length < 4) return null

        // 1. "time in <zone>" / "now in <zone>"
        currentTimeRegex.matchEntire(trimmed)?.let { m ->
            val target = resolveZone(m.groupValues[1], localZone) ?: return@let
            return buildResult(
                sourceZdt = now.atZone(localZone),
                sourceLabel = "Local",
                targetZone = target.first,
                targetLabel = target.second,
            )
        }

        // 2. "<time> [srcZone] in/to <targetZone>"
        convertTimeRegex.matchEntire(trimmed)?.let { m ->
            var hour = m.groupValues[1].toIntOrNull() ?: return@let
            val minute = m.groupValues[2].toIntOrNull() ?: 0
            val amPm = m.groupValues[3].lowercase()
            val srcToken = m.groupValues[4].trim()
            val dstToken = m.groupValues[5].trim()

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

            val src = if (srcToken.isNotEmpty()) {
                resolveZone(srcToken, localZone) ?: return@let
            } else {
                localZone to "Local"
            }
            val dst = resolveZone(dstToken, localZone) ?: return@let

            val srcDate = now.atZone(src.first).toLocalDate()
            val srcZdt = ZonedDateTime.of(srcDate, LocalTime.of(hour, minute), src.first)
            return buildResult(
                sourceZdt = srcZdt,
                sourceLabel = src.second,
                targetZone = dst.first,
                targetLabel = dst.second,
            )
        }

        // 3. "<srcZone> to/in <dstZone>" (current time comparison)
        zoneToZoneRegex.matchEntire(trimmed)?.let { m ->
            val src = resolveZone(m.groupValues[1], localZone) ?: return@let
            val dst = resolveZone(m.groupValues[2], localZone) ?: return@let
            return buildResult(
                sourceZdt = now.atZone(src.first),
                sourceLabel = src.second,
                targetZone = dst.first,
                targetLabel = dst.second,
            )
        }

        return null
    }

    private fun buildResult(
        sourceZdt: ZonedDateTime,
        sourceLabel: String,
        targetZone: ZoneId,
        targetLabel: String,
    ): TimezoneResult {
        val targetZdt = sourceZdt.withZoneSameInstant(targetZone)
        val dayDiff = ChronoUnit.DAYS.between(sourceZdt.toLocalDate(), targetZdt.toLocalDate())
        val dayShift = when {
            dayDiff == 0L -> targetZdt.format(dateFmt)
            dayDiff > 0L -> "${targetZdt.format(dateFmt)} (+${dayDiff}d)"
            else -> "${targetZdt.format(dateFmt)} (${dayDiff}d)"
        }

        val diffSec = targetZdt.offset.totalSeconds - sourceZdt.offset.totalSeconds
        val sign = if (diffSec >= 0) "+" else "-"
        val absMin = abs(diffSec) / 60
        val diffHours = absMin / 60
        val diffRemMin = absMin % 60
        val offsetDelta = when {
            diffSec == 0 -> "Same offset"
            diffRemMin == 0 -> "${sign}${diffHours}h"
            else -> "${sign}${diffHours}h ${diffRemMin}m"
        }

        val srcFormatted = sourceZdt.format(timeFmt)
        val dstFormatted = targetZdt.format(timeFmt)
        val copy = "$dstFormatted $targetLabel ($srcFormatted $sourceLabel)"

        return TimezoneResult(
            sourceLabel = sourceLabel,
            sourceTimeFormatted = srcFormatted,
            targetLabel = targetLabel,
            targetTimeFormatted = dstFormatted,
            dayShiftLabel = dayShift,
            offsetDeltaLabel = offsetDelta,
            copyText = copy,
        )
    }
}

data class QuickContactItem(
    val contactId: Long,
    val lookupKey: String?,
    val name: String,
    val phoneNumber: String,
    val photoUri: Uri?,
    val isStarred: Boolean,
) {
    fun openContactCard(context: Context) {
        val uri = if (!lookupKey.isNullOrBlank()) {
            ContactsContract.Contacts.getLookupUri(contactId, lookupKey)
        } else {
            ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId)
        }
        context.tryStartActivity(
            Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun call(context: Context) {
        context.tryStartActivity(
            Intent(Intent.ACTION_DIAL, "tel:${Uri.encode(phoneNumber)}".toUri())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun whatsApp(context: Context) {
        val digits = phoneNumber.filter { it.isDigit() }
        if (digits.length < 6) return
        context.tryStartActivity(
            Intent(Intent.ACTION_VIEW, "https://wa.me/$digits".toUri())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun sms(context: Context) {
        context.tryStartActivity(
            Intent(Intent.ACTION_SENDTO, "smsto:${Uri.encode(phoneNumber)}".toUri())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

suspend fun loadQuickContacts(context: Context, limit: Int = 16): List<QuickContactItem> =
    withContext(Dispatchers.IO) {
        // Starred first, then whoever was added or edited most recently. Some contact providers
        // cannot sort by the edit time, so the second order leaves it out.
        val orders = listOf(
            "${Phone.STARRED} DESC, ${Phone.CONTACT_LAST_UPDATED_TIMESTAMP} DESC, ${Phone.DISPLAY_NAME_PRIMARY} ASC",
            "${Phone.STARRED} DESC, ${Phone.DISPLAY_NAME_PRIMARY} ASC",
        )
        for (order in orders) {
            try {
                return@withContext queryQuickContacts(context, order, limit)
            } catch (_: SecurityException) {
                // Permission not granted
                return@withContext emptyList()
            } catch (_: Exception) {
            }
        }
        emptyList()
    }

private fun queryQuickContacts(context: Context, order: String, limit: Int): List<QuickContactItem> {
    val results = mutableListOf<QuickContactItem>()
    val seenIds = mutableSetOf<Long>()
    val projection = arrayOf(
        Phone.CONTACT_ID,
        Phone.LOOKUP_KEY,
        Phone.DISPLAY_NAME_PRIMARY,
        Phone.NUMBER,
        Phone.PHOTO_THUMBNAIL_URI,
        Phone.STARRED,
    )
    context.contentResolver.query(
        Phone.CONTENT_URI,
        projection,
        "${Phone.NUMBER} IS NOT NULL",
        null,
        order,
    )?.use { cursor ->
        val idCol = cursor.getColumnIndexOrThrow(Phone.CONTACT_ID)
        val lookupCol = cursor.getColumnIndexOrThrow(Phone.LOOKUP_KEY)
        val nameCol = cursor.getColumnIndexOrThrow(Phone.DISPLAY_NAME_PRIMARY)
        val numCol = cursor.getColumnIndexOrThrow(Phone.NUMBER)
        val photoCol = cursor.getColumnIndexOrThrow(Phone.PHOTO_THUMBNAIL_URI)
        val starredCol = cursor.getColumnIndexOrThrow(Phone.STARRED)

        while (cursor.moveToNext() && results.size < limit) {
            val contactId = cursor.getLong(idCol)
            if (!seenIds.add(contactId)) continue
            val name = cursor.getString(nameCol)?.takeIf { it.isNotBlank() } ?: continue
            val number = cursor.getString(numCol)?.takeIf { it.isNotBlank() } ?: continue
            results.add(
                QuickContactItem(
                    contactId = contactId,
                    lookupKey = cursor.getString(lookupCol),
                    name = name,
                    phoneNumber = number,
                    photoUri = cursor.getString(photoCol)?.toUri(),
                    isStarred = cursor.getInt(starredCol) == 1,
                )
            )
        }
    }
    return results
}
