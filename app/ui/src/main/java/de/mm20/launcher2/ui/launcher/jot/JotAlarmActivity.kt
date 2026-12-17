package de.mm20.launcher2.ui.launcher.jot

import android.app.KeyguardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.ui.R
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class JotAlarmActivity : ComponentActivity() {

    private var taskIdState = mutableStateOf("")
    private var taskTextState = mutableStateOf("")
    private var snoozeCountState = mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val km = getSystemService(KeyguardManager::class.java)
            if (km?.isKeyguardLocked == true) {
                km.requestDismissKeyguard(this, null)
            }
        }

        readExtras(intent)

        setContent {
            JotAlarmScreen(
                taskText = taskTextState.value,
                snoozeCount = snoozeCountState.value,
                onMarkDone = {
                    val id = taskIdState.value
                    JotAlarmRingManager.stop()
                    if (id.isNotBlank() && id != JotAlarmScheduler.PREVIEW_TASK_ID) {
                        JotBoardRepository.markCompleted(this, id)
                    }
                    finishAndRemoveTask()
                },
                onSnoozeMinutes = { mins ->
                    val id = taskIdState.value
                    JotAlarmRingManager.stop()
                    if (id.isNotBlank() && id != JotAlarmScheduler.PREVIEW_TASK_ID) {
                        JotBoardRepository.snoozeTask(this, id, delayMinutes = mins, promoteToAlarm = true)
                    }
                    finishAndRemoveTask()
                },
                onSnoozeMorning = {
                    val id = taskIdState.value
                    JotAlarmRingManager.stop()
                    if (id.isNotBlank() && id != JotAlarmScheduler.PREVIEW_TASK_ID) {
                        JotBoardRepository.snoozeTask(
                            this,
                            id,
                            targetTimeMillis = JotTimeParser.nextMorningMillis(),
                            promoteToAlarm = true,
                        )
                    }
                    finishAndRemoveTask()
                },
                onDismissKeep = {
                    val id = taskIdState.value
                    JotAlarmRingManager.stop()
                    if (id.isNotBlank() && id != JotAlarmScheduler.PREVIEW_TASK_ID) {
                        JotAlarmScheduler.dismissNotification(this, id)
                    }
                    finishAndRemoveTask()
                },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readExtras(intent)
    }

    private fun readExtras(intent: Intent?) {
        val id = intent?.getStringExtra(JotAlarmScheduler.EXTRA_TASK_ID).orEmpty()
        val stored = if (id.isNotBlank()) JotBoardRepository.getTask(this, id) else null
        taskIdState.value = id
        taskTextState.value = stored?.text
            ?: intent?.getStringExtra(JotAlarmScheduler.EXTRA_TASK_TEXT)
            ?: "Scheduled reminder"
        snoozeCountState.value = stored?.snoozeCount
            ?: intent?.getIntExtra(JotAlarmScheduler.EXTRA_SNOOZE_COUNT, 0)
            ?: 0
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
            JotAlarmRingManager.stop()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onDestroy() {
        if (isFinishing) {
            JotAlarmRingManager.stop()
        }
        super.onDestroy()
    }
}

@Composable
private fun JotAlarmScreen(
    taskText: String,
    snoozeCount: Int,
    onMarkDone: () -> Unit,
    onSnoozeMinutes: (Int) -> Unit,
    onSnoozeMorning: () -> Unit,
    onDismissKeep: () -> Unit,
) {
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(15_000L)
        }
    }

    val clockLabel = remember(nowMillis) {
        val zdt = Instant.ofEpochMilli(nowMillis).atZone(ZoneId.systemDefault())
        zdt.format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()))
    }

    val infiniteTransition = rememberInfiniteTransition(label = "alarm_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_scale",
    )

    val alarmRed = Color(0xFFFF4D4F)
    val bgBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF1A070A),
            Color(0xFF07090D),
            Color(0xFF040507),
        )
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBrush)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top urgency badge + live clock
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(top = 12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = alarmRed.copy(alpha = 0.20f),
                    border = BorderStroke(1.dp, alarmRed.copy(alpha = 0.55f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.alarm_24px),
                            contentDescription = null,
                            tint = alarmRed,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = if (snoozeCount > 0) "JOT ALARM · SNOOZED ${snoozeCount}×" else "JOT ALARM",
                            color = Color(0xFFFFC1C1),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp,
                        )
                    }
                }
                Text(
                    text = clockLabel,
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Medium,
                )
            }

            // Center pulsing halo + unmistakable task headline
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(104.dp)
                            .scale(pulseScale)
                            .background(alarmRed.copy(alpha = 0.16f), CircleShape)
                    )
                    Surface(
                        modifier = Modifier.size(72.dp),
                        shape = CircleShape,
                        color = alarmRed.copy(alpha = 0.26f),
                        border = BorderStroke(1.5.dp, alarmRed.copy(alpha = 0.75f)),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(R.drawable.alarm_24px),
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(34.dp),
                            )
                        }
                    }
                }

                Text(
                    text = taskText,
                    color = Color.White,
                    fontSize = 32.sp,
                    lineHeight = 40.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
            }

            // Bottom action deck: Done, Snooze presets, Dismiss
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Button(
                    onClick = onMarkDone,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF22C55E),
                        contentColor = Color(0xFF041309),
                    ),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.check_24px),
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = "Mark Done",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SnoozePillButton(
                        label = "+10m",
                        onClick = { onSnoozeMinutes(10) },
                        modifier = Modifier.weight(1f),
                    )
                    SnoozePillButton(
                        label = "+30m",
                        onClick = { onSnoozeMinutes(30) },
                        modifier = Modifier.weight(1f),
                    )
                    SnoozePillButton(
                        label = "+1h",
                        onClick = { onSnoozeMinutes(60) },
                        modifier = Modifier.weight(1f),
                    )
                    SnoozePillButton(
                        label = "8 AM",
                        onClick = onSnoozeMorning,
                        modifier = Modifier.weight(1f),
                    )
                }

                TextButton(
                    onClick = onDismissKeep,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    Text(
                        text = "Dismiss (Keep on Home Board)",
                        color = Color.White.copy(alpha = 0.68f),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

@Composable
private fun SnoozePillButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.height(50.dp),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = Color.White.copy(alpha = 0.08f),
            contentColor = Color.White,
        ),
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
        )
    }
}
