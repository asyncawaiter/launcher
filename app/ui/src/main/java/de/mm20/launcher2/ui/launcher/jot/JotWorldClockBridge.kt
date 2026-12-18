package de.mm20.launcher2.ui.launcher.jot

import android.content.Context
import android.content.Intent
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * Cross-app intent contract between Launcher JotBoard (`de.mm20.launcher2.release`)
 * and Zoneboard (`dev.abhishek.zoneboard`).
 *
 * - Flow A ([ACTION_PICK_TIME]): Launcher launches Zoneboard's `TimePickerActivity`
 *   for a 1-minute-precision UTC instant + source timezone metadata.
 * - Flow B ([ACTION_ADD_JOT]): Zoneboard launches Launcher's [JotQuickAddActivity]
 *   with a dialed world time to create a home-screen Jot (defaulting to full-screen Alarm).
 */
internal object JotWorldClockBridge {
    const val ACTION_PICK_TIME = "dev.abhishek.zoneboard.ACTION_PICK_TIME"
    const val ACTION_ADD_JOT = "dev.abhishek.launcher.ACTION_ADD_JOT"

    const val EXTRA_INITIAL_EPOCH_MS = "initial_epoch_ms"
    const val EXTRA_INITIAL_ZONE_ID = "initial_zone_id"
    const val EXTRA_PROMPT_TEXT = "prompt_text"

    const val EXTRA_EPOCH_MS = "epoch_ms"
    const val EXTRA_ZONE_ID = "zone_id"
    const val EXTRA_CITY_NAME = "city_name"
    const val EXTRA_FORMATTED_LABEL = "formatted_label"
    const val EXTRA_TEXT = "text"
    const val EXTRA_ALERT_TIER = "alert_tier"
    const val EXTRA_AUTO_SAVE = "auto_save"

    private val time12hFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
    private val time24hFmt = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())

    data class WorldTimePickResult(
        val epochMs: Long,
        val zoneId: String?,
        val cityName: String?,
        val formattedLabel: String?,
    )

    data class IncomingJotRequest(
        val epochMs: Long,
        val zoneId: String?,
        val cityName: String?,
        val formattedLabel: String?,
        val text: String?,
        val alertTier: JotAlertTier,
        val autoSave: Boolean,
    )

    fun isZoneboardPickerAvailable(context: Context): Boolean = runCatching {
        val intent = Intent(ACTION_PICK_TIME).addCategory(Intent.CATEGORY_DEFAULT)
        context.packageManager.resolveActivity(intent, 0) != null
    }.getOrDefault(false)

    fun buildPickTimeIntent(
        initialEpochMs: Long? = null,
        initialZoneId: String? = null,
        promptText: String? = null,
    ): Intent = Intent(ACTION_PICK_TIME).apply {
        addCategory(Intent.CATEGORY_DEFAULT)
        if (initialEpochMs != null && initialEpochMs > 0L) {
            putExtra(EXTRA_INITIAL_EPOCH_MS, initialEpochMs)
        }
        initialZoneId?.trim()?.takeIf { it.isNotEmpty() }?.let {
            putExtra(EXTRA_INITIAL_ZONE_ID, it)
        }
        promptText?.trim()?.takeIf { it.isNotEmpty() }?.let {
            putExtra(EXTRA_PROMPT_TEXT, it)
        }
    }

    fun parsePickTimeResult(data: Intent?): WorldTimePickResult? {
        data ?: return null
        val epochMs = data.getLongExtra(EXTRA_EPOCH_MS, -1L)
        if (epochMs <= 0L) return null
        return WorldTimePickResult(
            epochMs = epochMs,
            zoneId = data.getStringExtra(EXTRA_ZONE_ID)?.trim()?.takeIf { it.isNotEmpty() },
            cityName = data.getStringExtra(EXTRA_CITY_NAME)?.trim()?.takeIf { it.isNotEmpty() },
            formattedLabel = data.getStringExtra(EXTRA_FORMATTED_LABEL)?.trim()?.takeIf { it.isNotEmpty() },
        )
    }

    fun parseIncomingJotIntent(intent: Intent?): IncomingJotRequest? {
        intent ?: return null
        if (intent.action != ACTION_ADD_JOT) return null
        val epochMs = intent.getLongExtra(EXTRA_EPOCH_MS, -1L)
        if (epochMs <= 0L) return null
        val tier = when (intent.getStringExtra(EXTRA_ALERT_TIER)?.trim()?.lowercase(Locale.ROOT)) {
            "nudge" -> JotAlertTier.Nudge
            "passive" -> JotAlertTier.Passive
            else -> JotAlertTier.Alarm
        }
        return IncomingJotRequest(
            epochMs = epochMs,
            zoneId = intent.getStringExtra(EXTRA_ZONE_ID)?.trim()?.takeIf { it.isNotEmpty() },
            cityName = intent.getStringExtra(EXTRA_CITY_NAME)?.trim()?.takeIf { it.isNotEmpty() },
            formattedLabel = intent.getStringExtra(EXTRA_FORMATTED_LABEL)?.trim()?.takeIf { it.isNotEmpty() },
            text = intent.getStringExtra(EXTRA_TEXT)?.trim()?.takeIf { it.isNotEmpty() },
            alertTier = tier,
            autoSave = intent.getBooleanExtra(EXTRA_AUTO_SAVE, false),
        )
    }

    /**
     * Formats the time in the picked world timezone (e.g. `9:00 AM Singapore`), or returns `null`
     * when the source timezone is absent or identical to the local timezone.
     */
    fun formatSourceZoneTag(
        dueAt: Long,
        sourceCity: String?,
        sourceZoneId: String?,
        twentyFourHours: Boolean,
        localZone: ZoneId = ZoneId.systemDefault(),
    ): String? {
        val rawZone = sourceZoneId?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val zone = runCatching { ZoneId.of(rawZone) }.getOrNull() ?: return null
        val instant = Instant.ofEpochMilli(dueAt)
        val sameZone = zone.id == localZone.id && zone.rules.getOffset(instant) == localZone.rules.getOffset(instant)
        if (sameZone) return null

        val zoned = instant.atZone(zone)
        val timePart = zoned.format(if (twentyFourHours) time24hFmt else time12hFmt)
        val label = sourceCity?.trim()?.takeIf { it.isNotEmpty() }
            ?: zone.getDisplayName(TextStyle.SHORT, Locale.getDefault())
        return "$timePart $label"
    }
}
