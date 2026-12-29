package de.mm20.launcher2.ui.launcher.jot

import android.app.KeyguardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.text.format.DateFormat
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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.ui.R
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class JotAlarmActivity : ComponentActivity() {

    private var taskIdState = mutableStateOf("")
    private var taskTextState = mutableStateOf("")
    private var snoozeCountState = mutableStateOf(0)
    private var dueLabelState = mutableStateOf<String?>(null)
    private var sourceCityState = mutableStateOf<String?>(null)
    private var sourceZoneIdState = mutableStateOf<String?>(null)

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
                dueLabel = dueLabelState.value,
                sourceCity = sourceCityState.value,
                sourceZoneId = sourceZoneIdState.value,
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
                onSnoozeUntil = { millis ->
                    val id = taskIdState.value
                    JotAlarmRingManager.stop()
                    if (id.isNotBlank() && id != JotAlarmScheduler.PREVIEW_TASK_ID) {
                        JotBoardRepository.snoozeTask(
                            this,
                            id,
                            targetTimeMillis = millis,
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
        dueLabelState.value = stored?.let { JotAlarmScheduler.upcomingDueLabel(this, it) }
        sourceCityState.value = stored?.sourceCity
        sourceZoneIdState.value = stored?.sourceZoneId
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

/**
 * The full-screen alarm. Black, so it is calm on an OLED panel in a dark room, with a slow
 * breathing glow as the only motion. The jot is the headline; the actions sit in the bottom
 * third and are large enough to hit half asleep: one unmistakable Done, four snooze lengths, and
 * a quieter way to silence it while keeping the jot.
 */
@Composable
private fun JotAlarmScreen(
    taskText: String,
    snoozeCount: Int,
    dueLabel: String?,
    sourceCity: String?,
    sourceZoneId: String?,
    onMarkDone: () -> Unit,
    onSnoozeMinutes: (Int) -> Unit,
    onSnoozeUntil: (Long) -> Unit,
    onDismissKeep: () -> Unit,
) {
    val context = LocalContext.current
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(15_000L)
        }
    }
    val twentyFourHours = remember(context) { DateFormat.is24HourFormat(context) }
    var pickingTime by remember { mutableStateOf(false) }
    val clockLabel = remember(nowMillis / 60_000L, twentyFourHours) {
        val pattern = if (twentyFourHours) "HH:mm" else "h:mm"
        Instant.ofEpochMilli(nowMillis)
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
    }
    val worldClockLabel = remember(nowMillis / 60_000L, sourceCity, sourceZoneId, twentyFourHours) {
        JotWorldClockBridge.formatSourceZoneTag(
            dueAt = nowMillis,
            sourceCity = sourceCity,
            sourceZoneId = sourceZoneId,
            twentyFourHours = twentyFourHours,
        )
    }

    if (pickingTime) {
        MaterialTheme(colorScheme = AlarmDialogColors) {
            JotClockDialog(
                initial = remember { LocalTime.now().plusHours(1).withMinute(0) },
                twentyFourHours = twentyFourHours,
                onDismiss = { pickingTime = false },
                onConfirm = { onSnoozeUntil(JotTimeParser.nextTimeMillis(it)) },
                confirmLabel = { time ->
                    val at = JotTimeParser.nextTimeMillis(time, nowMillis)
                    val tomorrow = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate() != LocalDate.now()
                    val pattern = if (twentyFourHours) "HH:mm" else "h:mm a"
                    val label = time.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
                    if (tomorrow) "Snooze to tomorrow $label" else "Snooze to $label"
                },
            )
        }
    }

    // Read in the draw phase only, so the pulse never recomposes the screen.
    val glow = rememberInfiniteTransition(label = "alarm_glow").animateFloat(
        initialValue = 0.16f,
        targetValue = 0.34f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "alarm_glow_alpha",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .drawBehind {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            JotColors.Alarm.copy(alpha = glow.value),
                            Color.Transparent,
                        ),
                        center = Offset(size.width / 2f, 0f),
                        radius = size.maxDimension * 0.6f,
                    )
                )
            }
            .systemBarsPadding()
            .padding(horizontal = 24.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.padding(top = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.alarm_24px),
                    contentDescription = null,
                    tint = JotColors.Alarm,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = if (snoozeCount > 0) "Alarm · snoozed $snoozeCount×" else "Alarm",
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Text(
                text = clockLabel,
                color = Color.White,
                fontSize = 72.sp,
                lineHeight = 80.sp,
                fontWeight = FontWeight.Light,
                letterSpacing = (-2).sp,
                maxLines = 1,
                softWrap = false,
            )
            if (worldClockLabel != null) {
                Row(
                    modifier = Modifier.padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.public_20px),
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.64f),
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = worldClockLabel,
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            if (dueLabel != null) {
                Text(
                    text = dueLabel,
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }

            // The jot takes whatever room is left and scrolls if it is a long one, so it can
            // never push the buttons off screen.
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = taskText,
                    color = Color.White,
                    fontSize = 30.sp,
                    lineHeight = 38.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            }

            Text(
                text = "Snooze",
                color = Color.White.copy(alpha = 0.56f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, bottom = 8.dp),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AlarmSnoozeButton("10 min", onClick = { onSnoozeMinutes(10) }, Modifier.weight(1f))
                AlarmSnoozeButton("30 min", onClick = { onSnoozeMinutes(30) }, Modifier.weight(1f))
                AlarmSnoozeButton("1 hour", onClick = { onSnoozeMinutes(60) }, Modifier.weight(1f))
                AlarmSnoozeButton("8 AM", onClick = { onSnoozeUntil(JotTimeParser.nextMorningMillis()) }, Modifier.weight(1f))
            }

            Spacer(Modifier.height(8.dp))

            AlarmSnoozeButton(
                label = "Custom time",
                onClick = {
                    // Nobody can pick a time with the alarm blaring, same as the volume keys
                    JotAlarmRingManager.stop()
                    pickingTime = true
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
            )

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(76.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(Color.White)
                    .clickable(role = Role.Button, onClick = onMarkDone),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.check_24px),
                    contentDescription = null,
                    tint = Color.Black,
                    modifier = Modifier.size(26.dp),
                )
                Spacer(Modifier.size(10.dp))
                Text(
                    text = "Done",
                    color = Color.Black,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                )
            }

            Spacer(Modifier.height(4.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(role = Role.Button, onClick = onDismissKeep),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Dismiss, keep jot",
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** The alarm is always black and white, whatever the launcher's theme is. */
private val AlarmDialogColors = darkColorScheme(
    primary = Color.White,
    onPrimary = Color.Black,
    primaryContainer = Color.White,
    onPrimaryContainer = Color.Black,
    tertiaryContainer = Color.White,
    onTertiaryContainer = Color.Black,
    surfaceContainerHigh = JotColors.SheetSurface,
    surfaceContainerHighest = Color(0xFF2A2F3B),
    onSurface = Color.White,
    onSurfaceVariant = Color.White.copy(alpha = 0.80f),
)

/** No inner padding, so four of these never squeeze their labels on a narrow cover screen. */
@Composable
private fun AlarmSnoozeButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = modifier
            .fillMaxHeight()
            .clip(shape)
            .background(Color.White.copy(alpha = 0.10f))
            .border(1.dp, Color.White.copy(alpha = 0.10f), shape)
            .clickable(role = Role.Button, onClickLabel = "Snooze $label", onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
        )
    }
}
