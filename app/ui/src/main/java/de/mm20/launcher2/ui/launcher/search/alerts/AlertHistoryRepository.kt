package de.mm20.launcher2.ui.launcher.search.alerts

import android.content.Context
import de.mm20.launcher2.notifications.NotificationRepository
import de.mm20.launcher2.ui.launcher.search.command.NotificationAlertEngine
import de.mm20.launcher2.ui.utils.PrivateJsonFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * Keeps [AlertHistoryStore] up to date with the notification listener and saves it to
 * `alert_history.json`. Started once with the app, so alerts are recorded whether or not Search
 * has ever been opened.
 */
@OptIn(ExperimentalCoroutinesApi::class)
object AlertHistoryRepository : KoinComponent {

    private const val SaveDelayMillis = 1500L

    private val notificationRepository: NotificationRepository by inject()

    private val file = PrivateJsonFile("alert_history.json", ListSerializer(AlertRecord.serializer()))
    private val store = AlertHistoryStore()

    // One thread for the store and the file, so neither needs a lock.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    private var started = false
    private var loaded = false
    private var saveJob: Job? = null

    private val _records = MutableStateFlow<List<AlertRecord>>(emptyList())

    /** The whole history, newest first. [AlertHistoryStore.recent] picks what to show from it. */
    val records: StateFlow<List<AlertRecord>> = _records.asStateFlow()

    @Synchronized
    fun start(context: Context) {
        if (started) return
        started = true
        val appContext = context.applicationContext
        scope.launch {
            notificationRepository.notifications.conflate().collect { notifications ->
                if (!load(appContext)) return@collect
                val now = System.currentTimeMillis()
                val incoming = NotificationAlertEngine.buildAllItems(notifications, appContext)
                    // Ongoing notifications (music, downloads, calls) are status, not messages.
                    .filter { it.isClearable }
                    .map {
                        AlertRecord(
                            key = it.key,
                            packageName = it.packageName,
                            appLabel = it.appLabel,
                            title = it.title,
                            body = it.body,
                            postTime = it.postTime,
                            otpCode = it.otpCode,
                        )
                    }
                if (store.record(incoming, now)) publish(appContext)
            }
        }
    }

    /** False while storage is still locked after a boot; nothing is recorded until it opens. */
    private fun load(context: Context): Boolean {
        if (loaded) return true
        if (!file.isAvailable(context)) return false
        store.restore(file.read(context).orEmpty(), System.currentTimeMillis())
        loaded = true
        _records.value = store.records
        return true
    }

    private fun publish(context: Context) {
        _records.value = store.records
        saveJob?.cancel()
        saveJob = scope.launch {
            // Notifications arrive in bursts; one write covers the burst.
            delay(SaveDelayMillis)
            file.write(context, store.records)
        }
    }
}
