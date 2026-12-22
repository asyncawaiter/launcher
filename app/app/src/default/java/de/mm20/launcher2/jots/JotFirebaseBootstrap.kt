package de.mm20.launcher2.jots

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import de.mm20.launcher2.BuildConfig
import de.mm20.launcher2.ui.launcher.jot.JotSyncEngine

object JotFirebaseBootstrap {
    private const val TAG = "JotFirebaseBootstrap"

    fun init(context: Context) {
        val projectId = BuildConfig.JOTS_FIREBASE_PROJECT_ID
        val projectNumber = BuildConfig.JOTS_FIREBASE_PROJECT_NUMBER
        val appId = BuildConfig.JOTS_FIREBASE_APP_ID
        val apiKey = BuildConfig.JOTS_FIREBASE_API_KEY
        if (projectId.isBlank() || projectNumber.isBlank() || appId.isBlank() || apiKey.isBlank()) {
            return
        }
        val appCtx = context.applicationContext
        runCatching {
            if (FirebaseApp.getApps(appCtx).isEmpty()) {
                val options = FirebaseOptions.Builder()
                    .setProjectId(projectId)
                    .setGcmSenderId(projectNumber)
                    .setApplicationId(appId)
                    .setApiKey(apiKey)
                    .build()
                FirebaseApp.initializeApp(appCtx, options)
            }
            FirebaseMessaging.getInstance().token
                .addOnSuccessListener { token ->
                    if (!token.isNullOrBlank()) {
                        JotSyncEngine.onFcmToken(appCtx, token)
                    }
                }
                .addOnFailureListener { e ->
                    Log.w(TAG, "Failed to fetch FCM token: ${e.message}")
                }
        }.onFailure { e ->
            Log.w(TAG, "Failed to initialize Firebase for Jots sync", e)
        }
    }
}
