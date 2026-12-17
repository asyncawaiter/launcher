package de.mm20.launcher2.notifications

import android.app.ActivityOptions
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle

/**
 * The inline reply of a notification: the action that takes typed text. It only lives as long as
 * the notification it came from, and is never written anywhere.
 */
class ReplyAction private constructor(
    val label: String,
    private val intent: PendingIntent,
    private val inputs: Array<RemoteInput>,
    private val freeForm: RemoteInput,
) {
    /** Sends [text] as the reply. Returns false if the notification's app no longer accepts it. */
    fun send(context: Context, text: CharSequence): Boolean {
        val fillIn = Intent()
        val results = Bundle().apply { putCharSequence(freeForm.resultKey, text) }
        RemoteInput.addResultsToIntent(inputs, fillIn, results)
        if (Build.VERSION.SDK_INT >= 28) {
            RemoteInput.setResultsSource(fillIn, RemoteInput.SOURCE_FREE_FORM_INPUT)
        }
        return try {
            if (Build.VERSION.SDK_INT >= 34) {
                val options = ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                    )
                    .toBundle()
                intent.send(context, 0, fillIn, null, null, null, options)
            } else {
                intent.send(context, 0, fillIn)
            }
            true
        } catch (_: PendingIntent.CanceledException) {
            false
        }
    }

    companion object {
        /** The first action of [notification] that accepts free text, if it has one. */
        fun from(notification: android.app.Notification): ReplyAction? {
            for (action in notification.actions.orEmpty()) {
                val inputs = action.remoteInputs ?: continue
                val freeForm = inputs.firstOrNull { it.allowFreeFormInput } ?: continue
                val intent = action.actionIntent ?: continue
                return ReplyAction(
                    label = action.title?.toString().orEmpty(),
                    intent = intent,
                    inputs = inputs,
                    freeForm = freeForm,
                )
            }
            return null
        }
    }
}
