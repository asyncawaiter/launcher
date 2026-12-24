package de.mm20.launcher2.ui.launcher.jot

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.text.format.DateFormat
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.LauncherActivity

object JotAlarmScheduler {
    private const val TAG = "JotAlarmScheduler"

    const val CHANNEL_ALARM = "jot_board_alarm_v1"
    const val CHANNEL_NUDGE = "jot_board_nudge_v1"

    const val EXTRA_TASK_ID = "jot_task_id"
    const val PREVIEW_TASK_ID = "__jot_preview__"
    const val EXTRA_TASK_TEXT = "jot_task_text"
    const val EXTRA_ALERT_TIER = "jot_alert_tier"
    const val EXTRA_SNOOZE_COUNT = "jot_snooze_count"

    const val ACTION_FIRE_ALARM = "de.mm20.launcher2.jot.ACTION_FIRE_ALARM"
    const val ACTION_NOTIF_DONE = "de.mm20.launcher2.jot.ACTION_NOTIF_DONE"
    const val ACTION_NOTIF_SNOOZE_10 = "de.mm20.launcher2.jot.ACTION_NOTIF_SNOOZE_10"
    const val ACTION_NOTIF_SNOOZE_30 = "de.mm20.launcher2.jot.ACTION_NOTIF_SNOOZE_30"
    const val ACTION_NOTIF_DISMISS = "de.mm20.launcher2.jot.ACTION_NOTIF_DISMISS"

    fun requestCodeFor(taskId: String): Int = (taskId.hashCode() and 0x0FFFFFFF) or 0x10000000

    fun notificationIdFor(taskId: String): Int = (taskId.hashCode() and 0x0FFFFFFF) or 0x20000000

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ALARM) == null) {
            val alarmChannel = NotificationChannel(
                CHANNEL_ALARM,
                "JotBoard Full-Screen Alarms",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Full-screen wake-up alarms for high-priority home screen jots"
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
                enableVibration(true)
                // Sound is managed by JotAlarmRingManager so it loops until dismissed/snoozed.
                setSound(null, null)
            }
            nm.createNotificationChannel(alarmChannel)
        }
        if (nm.getNotificationChannel(CHANNEL_NUDGE) == null) {
            val nudgeChannel = NotificationChannel(
                CHANNEL_NUDGE,
                "JotBoard Reminders",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Time-sensitive reminder nudges for home screen jots"
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                enableVibration(true)
            }
            nm.createNotificationChannel(nudgeChannel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm != null && !nm.areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        }
        return true
    }

    fun canScheduleExactAlarms(context: Context): Boolean {
        val am = context.getSystemService(AlarmManager::class.java) ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun canUseFullScreenIntent(context: Context): Boolean {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            nm.canUseFullScreenIntent()
        } else {
            true
        }
    }

    fun notificationSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun exactAlarmSettingsIntent(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            notificationSettingsIntent(context)
        }

    fun fullScreenIntentSettingsIntent(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            notificationSettingsIntent(context)
        }

    fun syncTaskAlarm(context: Context, task: JotTask) {
        val now = System.currentTimeMillis()
        // Null when it should not ring, or is already overdue: editing or undoing never re-triggers.
        val triggerAt = JotScheduleMath.nextAlertAt(task, now)
        if (triggerAt == null) {
            cancelTaskAlarm(context, task.id)
            return
        }
        armTaskAlarm(context, task, triggerAt.coerceAtLeast(now + 1_000L))
    }

    fun armTaskAlarm(context: Context, task: JotTask, effectiveTrigger: Long) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val firePendingIntent = buildFirePendingIntent(context, task)

        try {
            if (task.alertTier == JotAlertTier.Alarm && canScheduleExactAlarms(context)) {
                val showIntent = Intent(context, LauncherActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                val showOp = PendingIntent.getActivity(
                    context,
                    requestCodeFor(task.id) xor 0x00FF00FF,
                    showIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                val info = AlarmManager.AlarmClockInfo(effectiveTrigger, showOp)
                am.setAlarmClock(info, firePendingIntent)
            } else if (canScheduleExactAlarms(context)) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, effectiveTrigger, firePendingIntent)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, effectiveTrigger, firePendingIntent)
            }
        } catch (se: SecurityException) {
            Log.w(TAG, "Exact alarm denied, falling back to inexact allow-while-idle", se)
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, effectiveTrigger, firePendingIntent)
        }
    }

    /** When the jot is due, for an alert that rings ahead of it. Null when it is due right now. */
    fun upcomingDueLabel(context: Context, task: JotTask): String? {
        val schedule = task.schedule ?: return null
        val now = System.currentTimeMillis()
        if (schedule.dueAt <= now + JotScheduleMath.LATE_ALERT_MS) return null
        val due = JotScheduleLabels.whenLabel(schedule, now, DateFormat.is24HourFormat(context))
        return "Due $due · ${JotScheduleLabels.relative(schedule, now)}"
    }

    fun cancelTaskAlarm(context: Context, taskId: String) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context, JotAlarmReceiver::class.java).apply {
            action = ACTION_FIRE_ALARM
            data = Uri.parse("jot://task/$taskId")
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCodeFor(taskId),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (pi != null) {
            am.cancel(pi)
            pi.cancel()
        }
    }

    fun dismissNotification(context: Context, taskId: String) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.cancel(notificationIdFor(taskId))
        JotAlarmRingManager.stopIfMatching(taskId)
    }

    fun launchAlarmNowForTest(context: Context, task: JotTask) {
        ensureChannels(context)
        val intent = Intent(context, JotAlarmActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            putExtra(EXTRA_TASK_ID, PREVIEW_TASK_ID)
            putExtra(EXTRA_TASK_TEXT, task.text)
            putExtra(EXTRA_SNOOZE_COUNT, task.snoozeCount)
        }
        JotAlarmRingManager.start(context, PREVIEW_TASK_ID)
        context.startActivity(intent)
    }

    fun postMissedAlarmNotification(context: Context, task: JotTask) {
        ensureChannels(context)
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val donePi = buildActionPendingIntent(context, ACTION_NOTIF_DONE, task.id, 11)
        val snooze30Pi = buildActionPendingIntent(context, ACTION_NOTIF_SNOOZE_30, task.id, 44)
        val openHomeIntent = Intent(context, LauncherActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val openHomePi = PendingIntent.getActivity(
            context,
            requestCodeFor(task.id) xor 0x0055AA55,
            openHomeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val dueLabel = task.schedule?.let {
            JotScheduleLabels.whenLabel(it, System.currentTimeMillis(), DateFormat.is24HourFormat(context))
        } ?: "earlier"
        val notification = NotificationCompat.Builder(context, CHANNEL_NUDGE)
            .setSmallIcon(R.drawable.alarm_24px)
            .setContentTitle("Missed Jot Alarm ($dueLabel)")
            .setContentText(task.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(task.text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(openHomePi)
            .addAction(R.drawable.check_20px, "Done", donePi)
            .addAction(R.drawable.schedule_24px, "+30m", snooze30Pi)
            .build()
        try {
            nm.notify(notificationIdFor(task.id), notification)
        } catch (e: SecurityException) {
            Log.w(TAG, "POST_NOTIFICATIONS not granted; missed alarm notice skipped", e)
        }
    }

    private fun buildFirePendingIntent(context: Context, task: JotTask): PendingIntent {
        val intent = Intent(context, JotAlarmReceiver::class.java).apply {
            action = ACTION_FIRE_ALARM
            data = Uri.parse("jot://task/${task.id}")
            putExtra(EXTRA_TASK_ID, task.id)
            putExtra(EXTRA_TASK_TEXT, task.text)
            putExtra(EXTRA_ALERT_TIER, task.alertTier.name)
            putExtra(EXTRA_SNOOZE_COUNT, task.snoozeCount)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCodeFor(task.id),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun buildActionPendingIntent(context: Context, action: String, taskId: String, salt: Int): PendingIntent {
        val intent = Intent(context, JotAlarmReceiver::class.java).apply {
            this.action = action
            data = Uri.parse("jot://action/$action/$taskId")
            putExtra(EXTRA_TASK_ID, taskId)
        }
        return PendingIntent.getBroadcast(
            context,
            (taskId.hashCode() xor salt) and 0x7FFFFFFF,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun postTriggeredNotification(
        context: Context,
        taskId: String,
        taskText: String,
        tier: JotAlertTier,
        snoozeCount: Int,
        dueLabel: String? = null,
    ) {
        ensureChannels(context)
        val nm = context.getSystemService(NotificationManager::class.java) ?: return

        val donePi = buildActionPendingIntent(context, ACTION_NOTIF_DONE, taskId, 11)
        val snooze10Pi = buildActionPendingIntent(context, ACTION_NOTIF_SNOOZE_10, taskId, 22)
        val dismissPi = buildActionPendingIntent(context, ACTION_NOTIF_DISMISS, taskId, 33)

        if (tier == JotAlertTier.Alarm) {
            val fullScreenIntent = Intent(context, JotAlarmActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
                putExtra(EXTRA_TASK_ID, taskId)
                putExtra(EXTRA_TASK_TEXT, taskText)
                putExtra(EXTRA_SNOOZE_COUNT, snoozeCount)
            }
            val fullScreenPi = PendingIntent.getActivity(
                context,
                requestCodeFor(taskId) xor 0x00AA55AA,
                fullScreenIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_ALARM)
                .setSmallIcon(R.drawable.alarm_24px)
                .setContentTitle("JOT ALARM")
                .setContentText(taskText)
                .setSubText(dueLabel)
                .setStyle(NotificationCompat.BigTextStyle().bigText(taskText))
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setAutoCancel(false)
                .setContentIntent(fullScreenPi)
                .setFullScreenIntent(fullScreenPi, true)
                .addAction(R.drawable.check_20px, "Done", donePi)
                .addAction(R.drawable.schedule_24px, "+10m", snooze10Pi)
                .addAction(R.drawable.close_20px, "Dismiss", dismissPi)
                .build()

            try {
                nm.notify(notificationIdFor(taskId), notification)
            } catch (e: SecurityException) {
                Log.w(TAG, "POST_NOTIFICATIONS not granted; alarm notification skipped", e)
            }
        } else {
            val openHomeIntent = Intent(context, LauncherActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            val openHomePi = PendingIntent.getActivity(
                context,
                requestCodeFor(taskId) xor 0x0055AA55,
                openHomeIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val snooze30Pi = buildActionPendingIntent(context, ACTION_NOTIF_SNOOZE_30, taskId, 44)

            val notification = NotificationCompat.Builder(context, CHANNEL_NUDGE)
                .setSmallIcon(R.drawable.notifications_24px)
                .setContentTitle(taskText)
                .setContentText(dueLabel ?: "From your home screen board")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .setContentIntent(openHomePi)
                .addAction(R.drawable.check_20px, "Done", donePi)
                .addAction(R.drawable.schedule_24px, "+10m", snooze10Pi)
                .addAction(R.drawable.schedule_24px, "+30m", snooze30Pi)
                .build()

            try {
                nm.notify(notificationIdFor(taskId), notification)
            } catch (e: SecurityException) {
                Log.w(TAG, "POST_NOTIFICATIONS not granted; nudge skipped", e)
            }
        }
    }
}

object JotAlarmRingManager {
    private const val TAG = "JotAlarmRingManager"
    private const val MAX_RING_MS = 5L * 60L * 1000L

    private val lock = Any()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var activeTaskId: String? = null
    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var autoStopRunnable: Runnable? = null

    fun start(context: Context, taskId: String) {
        synchronized(lock) {
            stopLocked()
            activeTaskId = taskId
            val appCtx = context.applicationContext

            try {
                val pm = appCtx.getSystemService(PowerManager::class.java)
                wakeLock = pm?.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "de.mm20.launcher2:JotAlarmWakeLock",
                )?.apply {
                    setReferenceCounted(false)
                    acquire(MAX_RING_MS)
                }
            } catch (e: Exception) {
                Log.w(TAG, "WakeLock failed", e)
            }

            try {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                if (uri != null) {
                    val rt = RingtoneManager.getRingtone(appCtx, uri)
                    rt?.audioAttributes = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        rt?.isLooping = true
                    }
                    rt?.play()
                    ringtone = rt
                }
            } catch (e: Exception) {
                Log.w(TAG, "Alarm ringtone failed", e)
            }

            try {
                val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    appCtx.getSystemService(VibratorManager::class.java)?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    appCtx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                }
                if (vib?.hasVibrator() == true) {
                    val timings = longArrayOf(0L, 450L, 250L, 450L, 700L)
                    val amplitudes = intArrayOf(0, 230, 0, 255, 0)
                    val effect = VibrationEffect.createWaveform(timings, amplitudes, 0)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val attrs = VibrationAttributes.Builder()
                            .setUsage(VibrationAttributes.USAGE_ALARM)
                            .build()
                        vib.vibrate(effect, attrs)
                    } else {
                        val audioAttrs = AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                        @Suppress("DEPRECATION")
                        vib.vibrate(effect, audioAttrs)
                    }
                    vibrator = vib
                }
            } catch (e: Exception) {
                Log.w(TAG, "Alarm vibration failed", e)
            }

            val stopJob = Runnable { stop() }
            autoStopRunnable = stopJob
            mainHandler.postDelayed(stopJob, MAX_RING_MS)
        }
    }

    fun stopIfMatching(taskId: String) {
        synchronized(lock) {
            if (activeTaskId == taskId) {
                stopLocked()
            }
        }
    }

    fun stop() {
        synchronized(lock) {
            stopLocked()
        }
    }

    private fun stopLocked() {
        autoStopRunnable?.let { mainHandler.removeCallbacks(it) }
        autoStopRunnable = null
        activeTaskId = null
        try {
            ringtone?.stop()
        } catch (_: Exception) {
        }
        ringtone = null
        try {
            vibrator?.cancel()
        } catch (_: Exception) {
        }
        vibrator = null
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: Exception) {
        }
        wakeLock = null
    }
}
