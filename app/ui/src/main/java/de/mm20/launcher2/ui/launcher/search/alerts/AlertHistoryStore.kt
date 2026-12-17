package de.mm20.launcher2.ui.launcher.search.alerts

import de.mm20.launcher2.ui.launcher.search.command.AlertSource
import de.mm20.launcher2.ui.launcher.search.command.NotificationAlertItem
import kotlinx.serialization.Serializable

/** What is kept of a notification once it is gone: its text, and nothing that could act on it. */
@Serializable
data class AlertRecord(
    val key: String,
    val packageName: String,
    val appLabel: String,
    val title: String,
    val body: String,
    val postTime: Long,
    val otpCode: String? = null,
)

/**
 * The notifications of the last 48 hours, newest first, so one that was swiped away can still be
 * found.
 *
 * A notification that is posted again with the same text is one record. One that is updated with
 * new text, such as a chat receiving another message, keeps its last [maxPerKey] versions.
 */
class AlertHistoryStore(
    private val capacity: Int = DefaultCapacity,
    private val maxAgeMillis: Long = DefaultMaxAgeMillis,
    private val maxPerKey: Int = DefaultMaxPerKey,
) {
    var records: List<AlertRecord> = emptyList()
        private set

    /** Adds [incoming] and drops what has become too old. Returns true if anything changed. */
    fun record(incoming: List<AlertRecord>, now: Long): Boolean {
        val fresh = incoming.filter { candidate ->
            records.none { it.key == candidate.key && it.title == candidate.title && it.body == candidate.body }
        }.distinctBy { Triple(it.key, it.title, it.body) }
        return replace(records + fresh, now)
    }

    /** Drops what is older than the window. Returns true if anything was dropped. */
    fun prune(now: Long): Boolean = replace(records, now)

    fun restore(saved: List<AlertRecord>, now: Long) {
        records = emptyList()
        replace(saved, now)
    }

    /**
     * What to show as recent: everything whose notification is no longer on screen. A notification
     * that is still active speaks for its own history.
     */
    fun recent(activeKeys: Set<String>, now: Long): List<AlertRecord> =
        recent(records, activeKeys, now, maxAgeMillis)

    private fun replace(candidates: List<AlertRecord>, now: Long): Boolean {
        val oldest = now - maxAgeMillis
        val perKey = HashMap<String, Int>()
        val next = candidates
            .asSequence()
            .filter { it.postTime >= oldest }
            .sortedByDescending { it.postTime }
            .filter { record ->
                val seen = perKey[record.key] ?: 0
                perKey[record.key] = seen + 1
                seen < maxPerKey
            }
            .take(capacity)
            .toList()
        if (next == records) return false
        records = next
        return true
    }

    companion object {
        const val DefaultCapacity = 200
        const val DefaultMaxAgeMillis = 48L * 60 * 60 * 1000
        const val DefaultMaxPerKey = 5

        /** [AlertHistoryStore.recent] for a snapshot of the records, newest first. */
        fun recent(
            records: List<AlertRecord>,
            activeKeys: Set<String>,
            now: Long,
            maxAgeMillis: Long = DefaultMaxAgeMillis,
        ): List<AlertRecord> {
            val oldest = now - maxAgeMillis
            return records.filter { it.key !in activeKeys && it.postTime >= oldest }
        }
    }
}

/** Puts everything Search knows about alerts into one list. */
object AlertFeed {

    /**
     * Active notifications first, with codes read from SMS among them, then what was dismissed in
     * the last 48 hours. A code is listed once, by the most useful source that has it: a live
     * notification, then an SMS, then history.
     *
     * @param active live notifications, in the order they should be shown.
     * @param sms codes found in the SMS inbox.
     * @param recent history that is no longer active, newest first.
     */
    fun merge(
        active: List<NotificationAlertItem>,
        sms: List<NotificationAlertItem>,
        recent: List<AlertRecord>,
    ): List<NotificationAlertItem> {
        val codes = active.mapNotNullTo(HashSet()) { it.otpCode }
        val fromSms = sms.filter { it.otpCode != null && codes.add(it.otpCode) }
        val live = (active + fromSms).sortedWith(
            compareByDescending<NotificationAlertItem> { it.otpCode != null }.thenByDescending { it.postTime }
        )
        val past = recent
            .filter { it.otpCode == null || codes.add(it.otpCode) }
            .map { it.toItem() }
        return live + past
    }

    private fun AlertRecord.toItem() = NotificationAlertItem(
        key = "recent:$key:$postTime",
        packageName = packageName,
        appLabel = appLabel,
        title = title,
        body = body,
        otpCode = otpCode,
        postTime = postTime,
        source = AlertSource.Recent,
    )
}
