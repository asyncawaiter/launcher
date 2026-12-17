package de.mm20.launcher2.ui.launcher.search.people

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CallLog
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import de.mm20.launcher2.ktx.tryStartActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The latest call with one number.
 *
 * @param name the name the dialer had for the number when the call was logged, if any.
 * @param calls how many calls with this number are in the window.
 */
data class RecentCall(
    val number: String,
    val name: String?,
    val type: Type,
    val timestamp: Long,
    val calls: Int = 1,
) {
    enum class Type { Incoming, Outgoing, Missed }

    val title: String get() = name?.takeIf { it.isNotBlank() } ?: number

    fun call(context: Context) {
        context.tryStartActivity(
            Intent(Intent.ACTION_DIAL, "tel:${Uri.encode(number)}".toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    /** False if the number is too short to be reachable on WhatsApp. */
    fun whatsApp(context: Context): Boolean {
        val digits = number.filter { it.isDigit() }
        if (digits.length < 7) return false
        return context.tryStartActivity(
            Intent(Intent.ACTION_VIEW, "https://wa.me/$digits".toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

/** Reads the call log, on the device and only once the user has allowed it. */
object RecentCalls {

    const val WindowMillis = 30L * 24 * 60 * 60 * 1000
    const val MaxCallers = 25

    /** Calls scanned to find [MaxCallers] different numbers. */
    private const val MaxRows = 400

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) ==
                PackageManager.PERMISSION_GRANTED

    suspend fun load(context: Context, now: Long = System.currentTimeMillis()): List<RecentCall> {
        if (!hasPermission(context)) return emptyList()
        return withContext(Dispatchers.IO) {
            try {
                val rows = ArrayList<RecentCall>()
                context.contentResolver.query(
                    CallLog.Calls.CONTENT_URI,
                    arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.TYPE, CallLog.Calls.DATE),
                    "${CallLog.Calls.DATE} >= ?",
                    arrayOf((now - WindowMillis).toString()),
                    "${CallLog.Calls.DATE} DESC",
                )?.use { cursor ->
                    while (cursor.moveToNext() && rows.size < MaxRows) {
                        val number = cursor.getString(0)?.trim().orEmpty()
                        // Withheld and unknown numbers are logged as empty or as a negative code.
                        if (number.count { it.isDigit() } < 3) continue
                        rows += RecentCall(
                            number = number,
                            name = cursor.getString(1),
                            type = when (cursor.getInt(2)) {
                                CallLog.Calls.OUTGOING_TYPE -> RecentCall.Type.Outgoing
                                CallLog.Calls.MISSED_TYPE, CallLog.Calls.REJECTED_TYPE -> RecentCall.Type.Missed
                                else -> RecentCall.Type.Incoming
                            },
                            timestamp = cursor.getLong(3),
                        )
                    }
                }
                dedupe(rows)
            } catch (_: Exception) {
                emptyList()
            }
        }
    }

    /** One entry per number, keeping the latest call. [calls] must be newest first. */
    fun dedupe(calls: List<RecentCall>, limit: Int = MaxCallers): List<RecentCall> {
        val byNumber = LinkedHashMap<String, RecentCall>()
        for (call in calls) {
            val key = numberKey(call.number)
            val seen = byNumber[key]
            byNumber[key] = when (seen) {
                null -> call
                else -> seen.copy(calls = seen.calls + 1, name = seen.name ?: call.name)
            }
        }
        return byNumber.values.take(limit)
    }

    /** The callers whose name or number contains [query]. */
    fun filter(calls: List<RecentCall>, query: String): List<RecentCall> {
        val text = query.trim()
        if (text.isEmpty()) return calls
        val digits = text.filter { it.isDigit() }
        val numeric = digits.length >= 3 && text.all { it.isDigit() || it in "+-() ." }
        return calls.filter { call ->
            when {
                numeric -> call.number.filter { it.isDigit() }.contains(digits)
                else -> call.name?.contains(text, ignoreCase = true) == true
            }
        }
    }

    /**
     * The same number written with and without a country code or trunk zero is one caller: the
     * last ten digits tell numbers apart well enough for a list of 25.
     */
    internal fun numberKey(number: String): String {
        val digits = number.filter { it.isDigit() }
        return if (digits.length > 10) digits.takeLast(10) else digits
    }
}
