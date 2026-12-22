package de.mm20.launcher2.ui.launcher.jot

import android.content.Context
import android.provider.Settings
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

internal data class JotSyncMergeResult(
    val board: List<JotTask>,
    val archive: List<JotTask>,
    val tombstones: Map<String, Long>,
    val boardChanged: Boolean,
    val archiveChanged: Boolean,
    val tombstonesChanged: Boolean,
    val alarmsToSync: List<JotTask>,
    val alarmsToCancel: List<String>,
)

/**
 * Pure last-write-wins (LWW) merger between local JotBoard + JotArchive + delete tombstones and
 * remote delta records returned by `/v1/sync`.
 */
internal fun mergeJotSyncState(
    localBoard: List<JotTask>,
    localArchive: List<JotTask>,
    localTombstones: Map<String, Long>,
    remote: List<JotTask>,
    nowMillis: Long,
    tombstoneRetentionMs: Long = 90L * 24L * 3600_000L,
): JotSyncMergeResult {
    val boardMap = LinkedHashMap<String, JotTask>(localBoard.size)
    localBoard.forEach { boardMap[it.id] = it }

    val archiveMap = LinkedHashMap<String, JotTask>(localArchive.size)
    localArchive.forEach { archiveMap[it.id] = it }

    val tombMap = LinkedHashMap<String, Long>(localTombstones)

    var boardChanged = false
    var archiveChanged = false
    var tombstonesChanged = false
    val alarmsToSync = ArrayList<JotTask>()
    val alarmsToCancel = ArrayList<String>()

    for (raw in remote) {
        val id = raw.id
        if (id.isBlank()) continue
        val localB = boardMap[id]
        val localA = archiveMap[id]
        val localT = tombMap[id]
        val localUpdated = maxOf(
            localB?.updatedAt ?: Long.MIN_VALUE,
            localA?.updatedAt ?: Long.MIN_VALUE,
            localT ?: Long.MIN_VALUE,
        )
        if (localUpdated != Long.MIN_VALUE && raw.updatedAt <= localUpdated) {
            continue
        }

        if (raw.deletedAt != null) {
            val removedFromBoard = boardMap.remove(id) != null
            val removedFromArchive = archiveMap.remove(id) != null
            if (removedFromBoard) boardChanged = true
            if (removedFromArchive) archiveChanged = true
            val nextTs = maxOf(raw.deletedAt, raw.updatedAt)
            if (tombMap[id] != nextTs) {
                tombMap[id] = nextTs
                tombstonesChanged = true
            }
            alarmsToCancel += id
        } else if (raw.archivedAt != null) {
            val normalized = raw.copy(pinned = false, deletedAt = null)
            if (boardMap.remove(id) != null) boardChanged = true
            if (tombMap.remove(id) != null) tombstonesChanged = true
            if (archiveMap[id] != normalized) {
                archiveMap[id] = normalized
                archiveChanged = true
            }
            alarmsToCancel += id
        } else {
            val normalized = if (raw.dueAt == null) {
                raw.copy(
                    alertTier = JotAlertTier.Passive,
                    sourceCity = null,
                    sourceZoneId = null,
                    deletedAt = null,
                    archivedAt = null,
                )
            } else {
                raw.copy(deletedAt = null, archivedAt = null)
            }
            if (archiveMap.remove(id) != null) archiveChanged = true
            if (tombMap.remove(id) != null) tombstonesChanged = true
            if (boardMap[id] != normalized) {
                boardMap[id] = normalized
                boardChanged = true
            }
            if (normalized.hasActiveTrigger) {
                alarmsToSync += normalized
            } else {
                alarmsToCancel += id
            }
        }
    }

    val cutoff = nowMillis - tombstoneRetentionMs
    val expired = tombMap.entries.filter { it.value < cutoff }.map { it.key }
    if (expired.isNotEmpty()) {
        expired.forEach { tombMap.remove(it) }
        tombstonesChanged = true
    }

    return JotSyncMergeResult(
        board = boardMap.values.toList(),
        archive = archiveMap.values.toList(),
        tombstones = tombMap,
        boardChanged = boardChanged,
        archiveChanged = archiveChanged,
        tombstonesChanged = tombstonesChanged,
        alarmsToSync = alarmsToSync,
        alarmsToCancel = alarmsToCancel,
    )
}

@Serializable
private data class SyncRequestPayload(
    val deviceId: String,
    val since: Long,
    val changes: List<JotTask>,
)

@Serializable
private data class SyncResponsePayload(
    val serverTime: Long = 0L,
    val applied: Int = 0,
    val changes: List<JotTask> = emptyList(),
)

@Serializable
private data class RegisterDevicePayload(
    val deviceId: String,
    val fcmToken: String,
    val platform: String = "android",
)

/**
 * Coordinates two-way delta sync between the Fold's local Jots store and the Cloudflare Worker + D1
 * backend, plus FCM token registration for instant wake-up through Deep Doze.
 *
 * Safe no-op when unconfigured (e.g., F-Droid or public builds without `local.properties` sync keys).
 */
object JotSyncEngine {
    private const val TAG = "JotSyncEngine"
    private const val PREFS_NAME = "jots_sync_prefs"
    private const val KEY_LAST_SYNC_AT = "last_sync_at"
    private const val KEY_FCM_TOKEN = "fcm_token"
    private const val KEY_FCM_TOKEN_UPLOADED = "fcm_token_uploaded"
    private const val PERIODIC_WORK_NAME = "jots_periodic_sync_v1"
    private const val RESUME_THROTTLE_MS = 5_000L
    private const val LOCAL_PUSH_DEBOUNCE_MS = 800L

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = true
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()

    @Volatile
    private var baseUrl: String = ""

    @Volatile
    private var apiToken: String = ""

    @Volatile
    private var lastResumeTriggerMs: Long = 0L

    @Volatile
    private var pendingMutationJob: Job? = null

    val isConfigured: Boolean
        get() = baseUrl.isNotBlank() && apiToken.isNotBlank()

    fun configure(syncUrl: String, token: String) {
        baseUrl = syncUrl.trim().trimEnd('/')
        apiToken = token.trim()
    }

    fun schedulePeriodicSync(context: Context) {
        if (!isConfigured) return
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val work = PeriodicWorkRequestBuilder<JotSyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()
        runCatching {
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                work,
            )
        }.onFailure {
            Log.w(TAG, "Failed to schedule periodic Jots sync", it)
        }
    }

    fun syncOnResume(context: Context) {
        if (!isConfigured) return
        val now = System.currentTimeMillis()
        if (now - lastResumeTriggerMs < RESUME_THROTTLE_MS) return
        lastResumeTriggerMs = now
        val appCtx = context.applicationContext
        scope.launch { syncNow(appCtx, reason = "home_resume") }
    }

    fun notifyLocalMutation(context: Context) {
        if (!isConfigured) return
        val appCtx = context.applicationContext
        pendingMutationJob?.cancel()
        pendingMutationJob = scope.launch {
            delay(LOCAL_PUSH_DEBOUNCE_MS)
            syncNow(appCtx, reason = "local_mutation")
        }
    }

    fun onFcmToken(context: Context, token: String) {
        val clean = token.trim()
        if (clean.isEmpty()) return
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val prevUploaded = prefs.getString(KEY_FCM_TOKEN_UPLOADED, null)
        prefs.edit().putString(KEY_FCM_TOKEN, clean).apply()
        if (clean == prevUploaded || !isConfigured) return
        scope.launch { registerFcmTokenLocked(appCtx, clean) }
    }

    suspend fun syncNow(context: Context, reason: String): Boolean {
        if (!isConfigured) return false
        val appCtx = context.applicationContext
        return withContext(Dispatchers.IO) {
            syncMutex.withLock {
                runCatching {
                    val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    // Upload any pending FCM token that couldn't register earlier (e.g. offline at boot).
                    val pendingToken = prefs.getString(KEY_FCM_TOKEN, null)
                    val uploadedToken = prefs.getString(KEY_FCM_TOKEN_UPLOADED, null)
                    if (!pendingToken.isNullOrBlank() && pendingToken != uploadedToken) {
                        registerFcmTokenLocked(appCtx, pendingToken)
                    }

                    val lastSyncAt = prefs.getLong(KEY_LAST_SYNC_AT, 0L)
                    // Slight overlap window guards against clock skew between phone and edge worker.
                    val exportSince = if (lastSyncAt > 0L) (lastSyncAt - 60_000L).coerceAtLeast(0L) else 0L
                    val localChanges = JotBoardRepository.exportForSync(appCtx, exportSince) ?: return@runCatching false

                    val reqPayload = SyncRequestPayload(
                        deviceId = resolveDeviceId(appCtx),
                        since = lastSyncAt,
                        changes = localChanges,
                    )
                    val respText = postJson("$baseUrl/v1/sync", json.encodeToString(reqPayload))
                        ?: return@runCatching false
                    val resp = json.decodeFromString<SyncResponsePayload>(respText)

                    val applied = JotBoardRepository.applyRemoteSync(appCtx, resp.changes)
                    if (applied && resp.serverTime > 0L) {
                        prefs.edit().putLong(KEY_LAST_SYNC_AT, resp.serverTime).apply()
                    }
                    Log.d(TAG, "Sync($reason) ok: pushed=${localChanges.size}, pulled=${resp.changes.size}")
                    applied
                }.onFailure {
                    Log.w(TAG, "Sync($reason) failed: ${it.message}")
                }.getOrDefault(false)
            }
        }
    }

    private fun registerFcmTokenLocked(appCtx: Context, token: String) {
        if (!isConfigured) return
        runCatching {
            val payload = RegisterDevicePayload(
                deviceId = resolveDeviceId(appCtx),
                fcmToken = token,
            )
            val resp = postJson("$baseUrl/v1/devices/register", json.encodeToString(payload))
            if (resp != null) {
                appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_FCM_TOKEN_UPLOADED, token)
                    .apply()
                Log.d(TAG, "Registered FCM token with jots-sync")
            }
        }.onFailure {
            Log.w(TAG, "Failed to register FCM token: ${it.message}")
        }
    }

    private fun postJson(urlString: String, body: String): String? {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10_000
            readTimeout = 15_000
            doOutput = true
            setRequestProperty("Authorization", "Bearer $apiToken")
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
        }
        return try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code in 200..299) {
                text
            } else {
                Log.w(TAG, "HTTP $code from $urlString: $text")
                null
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun resolveDeviceId(context: Context): String {
        val androidId = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull().orEmpty()
        return if (androidId.isNotBlank()) "android-$androidId" else "android-default"
    }
}

class JotSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        if (!JotSyncEngine.isConfigured) return Result.success()
        val ok = JotSyncEngine.syncNow(applicationContext, reason = "workmanager")
        return if (ok) Result.success() else Result.retry()
    }
}
