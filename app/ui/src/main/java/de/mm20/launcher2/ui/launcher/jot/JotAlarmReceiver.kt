package de.mm20.launcher2.ui.launcher.jot

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.UserManager
import android.util.Log

class JotAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getStringExtra(JotAlarmScheduler.EXTRA_TASK_ID) ?: return
        when (intent.action) {
            JotAlarmScheduler.ACTION_FIRE_ALARM -> handleFire(context, intent, taskId)
            JotAlarmScheduler.ACTION_NOTIF_DONE -> {
                JotAlarmRingManager.stop()
                JotBoardRepository.markCompleted(context, taskId)
            }
            JotAlarmScheduler.ACTION_NOTIF_SNOOZE_10 -> {
                JotAlarmRingManager.stop()
                JotBoardRepository.snoozeTask(context, taskId, delayMinutes = 10)
            }
            JotAlarmScheduler.ACTION_NOTIF_SNOOZE_30 -> {
                JotAlarmRingManager.stop()
                JotBoardRepository.snoozeTask(context, taskId, delayMinutes = 30)
            }
            JotAlarmScheduler.ACTION_NOTIF_DISMISS -> {
                JotAlarmRingManager.stop()
                JotAlarmScheduler.dismissNotification(context, taskId)
            }
        }
    }

    private fun handleFire(context: Context, intent: Intent, taskId: String) {
        val storedTask = JotBoardRepository.getTask(context, taskId)
        if (storedTask != null && storedTask.isCompleted) {
            JotAlarmScheduler.cancelTaskAlarm(context, taskId)
            return
        }

        val taskText = storedTask?.text
            ?: intent.getStringExtra(JotAlarmScheduler.EXTRA_TASK_TEXT)
            ?: "Scheduled jot"
        val tier = storedTask?.alertTier
            ?: intent.getStringExtra(JotAlarmScheduler.EXTRA_ALERT_TIER)?.let {
                runCatching { JotAlertTier.valueOf(it) }.getOrNull()
            }
            ?: JotAlertTier.Alarm
        val snoozeCount = storedTask?.snoozeCount
            ?: intent.getIntExtra(JotAlarmScheduler.EXTRA_SNOOZE_COUNT, 0)

        if (tier == JotAlertTier.Alarm) {
            JotAlarmRingManager.start(context, taskId)
        }

        JotAlarmScheduler.postTriggeredNotification(
            context = context,
            taskId = taskId,
            taskText = taskText,
            tier = tier,
            snoozeCount = snoozeCount,
            dueLabel = storedTask?.let { JotAlarmScheduler.upcomingDueLabel(context, it) },
        )

        // A jot has one alarm slot, and this alert has used it; arm what still has to ring.
        if (storedTask != null) {
            JotScheduleMath.alertAfterRinging(storedTask, System.currentTimeMillis())
                ?.let { JotAlarmScheduler.armTaskAlarm(context, storedTask, it) }
        }

        if (tier == JotAlertTier.Alarm) {
            val alarmActivity = Intent(context, JotAlarmActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
                putExtra(JotAlarmScheduler.EXTRA_TASK_ID, taskId)
                putExtra(JotAlarmScheduler.EXTRA_TASK_TEXT, taskText)
                putExtra(JotAlarmScheduler.EXTRA_SNOOZE_COUNT, snoozeCount)
            }
            try {
                context.startActivity(alarmActivity)
            } catch (e: Exception) {
                // Background activity start may be blocked while user is in another app;
                // full-screen intent notification + looping alarm tone still alert the user.
                Log.d("JotAlarmReceiver", "Direct alarm launch deferred to FSI/heads-up: ${e.message}")
            }
        }
    }
}

class JotAlarmBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val relevant = action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED ||
            action == AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
        if (!relevant) return

        val um = context.getSystemService(UserManager::class.java)
        if (um != null && !um.isUserUnlocked) return

        JotBoardRepository.rescheduleAllActiveAlarms(context)
    }
}
