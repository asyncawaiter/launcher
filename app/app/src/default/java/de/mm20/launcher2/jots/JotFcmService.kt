package de.mm20.launcher2.jots

import android.util.Log
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import de.mm20.launcher2.ui.launcher.jot.JotSyncEngine
import kotlinx.coroutines.runBlocking

/**
 * Receives high-priority data-only FCM wake pings from the `jots-sync` Cloudflare Worker so newly
 * created, rescheduled, or deleted jots sync and arm/cancel AlarmManager within ~1-2 seconds even
 * while the Fold is locked in Deep Doze.
 */
class JotFcmService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        JotSyncEngine.onFcmToken(applicationContext, token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        if (data["type"] != "jots_sync") return
        val reason = data["reason"] ?: "push"
        Log.d(TAG, "Received FCM wake for jots sync (reason=$reason)")
        runBlocking {
            JotSyncEngine.syncNow(applicationContext, reason = "fcm:$reason")
        }
    }

    private companion object {
        const val TAG = "JotFcmService"
    }
}
