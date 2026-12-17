package de.mm20.launcher2.ui.launcher.search.alerts

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Telephony
import androidx.core.content.ContextCompat
import de.mm20.launcher2.ui.launcher.search.command.AlertSource
import de.mm20.launcher2.ui.launcher.search.command.NotificationAlertEngine
import de.mm20.launcher2.ui.launcher.search.command.NotificationAlertItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads verification codes straight from the SMS inbox, for when the system hides them in the
 * notification. Nothing read here leaves the device or is written to disk.
 */
object SmsOtpReader {

    /** A code older than this has almost certainly expired. */
    const val WindowMillis = 10 * 60 * 1000L

    private const val MaxMessages = 20

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
                PackageManager.PERMISSION_GRANTED

    /** The codes received within [WindowMillis], newest first, one row per code. */
    suspend fun read(
        context: Context,
        now: Long = System.currentTimeMillis(),
    ): List<NotificationAlertItem> = withContext(Dispatchers.IO) {
        if (!hasPermission(context)) return@withContext emptyList()
        val smsApp = try {
            Telephony.Sms.getDefaultSmsPackage(context)
        } catch (_: RuntimeException) {
            null
        }.orEmpty()

        val items = mutableListOf<NotificationAlertItem>()
        try {
            context.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                arrayOf(Telephony.Sms._ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE),
                "${Telephony.Sms.DATE} >= ?",
                arrayOf((now - WindowMillis).toString()),
                "${Telephony.Sms.DATE} DESC",
            )?.use { cursor ->
                var read = 0
                while (cursor.moveToNext() && read++ < MaxMessages) {
                    val body = cursor.getString(2)?.takeIf { it.isNotBlank() } ?: continue
                    val sender = cursor.getString(1).orEmpty()
                    val code = NotificationAlertEngine.extractOtpCode(null, body) ?: continue
                    items += NotificationAlertItem(
                        key = "sms:${cursor.getLong(0)}",
                        packageName = smsApp,
                        appLabel = "SMS",
                        title = sender.ifBlank { "SMS" },
                        body = body,
                        otpCode = code,
                        postTime = cursor.getLong(3),
                        source = AlertSource.Sms,
                    )
                }
            }
        } catch (_: Exception) {
            // Permission revoked mid-query, or a provider that does not behave. No codes, then.
        }
        items.distinctBy { it.otpCode }
    }
}
