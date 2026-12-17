package de.mm20.launcher2.ui.launcher.jot

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import de.mm20.launcher2.ktx.tryStartActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.base.LocalTime
import de.mm20.launcher2.ui.component.DismissableBottomSheet
import de.mm20.launcher2.ui.locals.LocalIsUnfolded
import de.mm20.launcher2.ui.locals.LocalSnackbarHostState
import de.mm20.launcher2.ui.locals.LocalTimeFormat
import de.mm20.launcher2.ui.utils.isTwentyFourHours
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val SmokedGlassBg = Color(0xFF07090D).copy(alpha = 0.82f)
private val SmokedCardBg = Color(0xFF0A0D13).copy(alpha = 0.78f)
private val SmokedChipBg = Color(0xFF141922).copy(alpha = 0.92f)
private val GlassBorder = Color.White.copy(alpha = 0.11f)
private val AlarmCrimson = Color(0xFFFF5252)
private val NudgeAmber = Color(0xFFFFB74D)
private val MorningGold = Color(0xFFFFD580)
private val DoneMint = Color(0xFF4ADE80)

@Composable
fun JotBoard(
    modifier: Modifier = Modifier,
    onOpenClockApp: () -> Unit,
    onSwitchToClassicClock: () -> Unit,
    onScrollAtTopChanged: ((Boolean) -> Unit)? = null,
) {
    val context = LocalContext.current
    val isUnfolded = LocalIsUnfolded.current
    val rawTime = LocalTime.current
    val nowTime = (rawTime / 60_000L) * 60_000L
    val timeFormat = LocalTimeFormat.current
    val twentyFourHours = timeFormat.isTwentyFourHours(context)
    val haptic = LocalHapticFeedback.current
    val snackbarHostState = LocalSnackbarHostState.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(Unit) {
        JotBoardRepository.ensureLoaded(context)
        JotAlarmScheduler.ensureChannels(context)
    }

    val tasks by JotBoardRepository.tasks.collectAsState()

    var permissionVersion by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissionVersion++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var notifPromptAttempted by remember { mutableStateOf(false) }
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        permissionVersion++
        if (!granted && notifPromptAttempted) {
            context.tryStartActivity(JotAlarmScheduler.notificationSettingsIntent(context))
        }
        notifPromptAttempted = true
    }

    val hasNotifPerm = remember(permissionVersion) { JotAlarmScheduler.hasNotificationPermission(context) }
    val hasExactPerm = remember(permissionVersion) { JotAlarmScheduler.canScheduleExactAlarms(context) }
    val hasFsiPerm = remember(permissionVersion) { JotAlarmScheduler.canUseFullScreenIntent(context) }

    val activeTasks = remember(tasks) { tasks.filter { !it.isCompleted } }
    val completedTasks = remember(tasks) {
        tasks.filter { it.isCompleted }.sortedByDescending { it.completedAt ?: 0L }
    }
    val hasAnyAlarm = remember(activeTasks) { activeTasks.any { it.alertTier == JotAlertTier.Alarm && it.dueAt != null } }
    val hasAnyNudge = remember(activeTasks) { activeTasks.any { it.alertTier == JotAlertTier.Nudge && it.dueAt != null } }

    val scheduledTasks = remember(activeTasks) {
        activeTasks
            .filter { it.dueAt != null && it.alertTier != JotAlertTier.Passive }
            .sortedWith(
                compareBy<JotTask> { it.dueAt ?: Long.MAX_VALUE }
                    .thenByDescending { it.alertTier == JotAlertTier.Alarm }
            )
    }
    val scheduledIds = remember(scheduledTasks) { scheduledTasks.map { it.id }.toSet() }

    val morningTasks = remember(activeTasks, scheduledIds) {
        activeTasks
            .filter { it.bucket == JotBucket.Morning && it.id !in scheduledIds }
            .sortedWith(compareByDescending<JotTask> { it.pinned }.thenByDescending { it.createdAt })
    }

    val nowAndTodayTasks = remember(activeTasks, scheduledIds) {
        activeTasks
            .filter { it.id !in scheduledIds && it.bucket != JotBucket.Morning }
            .sortedWith(
                compareByDescending<JotTask> { it.pinned }
                    .thenBy { if (it.bucket == JotBucket.Now) 0 else 1 }
                    .thenByDescending { it.createdAt }
            )
    }

    val nextAlarmTask = remember(scheduledTasks) {
        scheduledTasks.firstOrNull { it.dueAt != null }
    }

    var editingTask by remember { mutableStateOf<JotTask?>(null) }
    var showDoneSection by remember { mutableStateOf(false) }

    val primaryListState = rememberLazyListState()
    val secondaryListState = rememberLazyListState()

    DisposableEffect(Unit) {
        onDispose {
            onScrollAtTopChanged?.invoke(true)
        }
    }

    LaunchedEffect(
        primaryListState.canScrollBackward,
        secondaryListState.canScrollBackward,
        isUnfolded,
    ) {
        val atTop = if (isUnfolded) {
            !primaryListState.canScrollBackward && !secondaryListState.canScrollBackward
        } else {
            !primaryListState.canScrollBackward
        }
        onScrollAtTopChanged?.invoke(atTop)
    }

    val onToggleComplete: (JotTask) -> Unit = { task ->
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val updated = JotBoardRepository.toggleComplete(context, task.id)
        if (updated?.isCompleted == true) {
            scope.launch {
                val res = snackbarHostState.showSnackbar(
                    message = "Done: ${task.text}",
                    actionLabel = "Undo",
                    duration = SnackbarDuration.Short,
                )
                if (res == SnackbarResult.ActionPerformed) {
                    JotBoardRepository.toggleComplete(context, task.id)
                }
            }
        }
    }

    val onTogglePin: (JotTask) -> Unit = { task ->
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        JotBoardRepository.togglePin(context, task.id)
    }

    val onDeleteTask: (JotTask) -> Unit = { task ->
        val removed = JotBoardRepository.deleteTask(context, task.id)
        if (removed != null) {
            scope.launch {
                val res = snackbarHostState.showSnackbar(
                    message = "Removed jot",
                    actionLabel = "Undo",
                    duration = SnackbarDuration.Short,
                )
                if (res == SnackbarResult.ActionPerformed) {
                    JotBoardRepository.restoreTask(context, removed)
                }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = if (isUnfolded) 16.dp else 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        JotBoardHeader(
            nowMillis = nowTime,
            twentyFourHours = twentyFourHours,
            activeCount = activeTasks.size,
            nextAlarmTask = nextAlarmTask,
            completedCount = completedTasks.size,
            showDoneSection = showDoneSection,
            onToggleShowDone = { showDoneSection = !showDoneSection },
            onClearDone = { JotBoardRepository.clearCompleted(context) },
            onOpenClockApp = onOpenClockApp,
            onTapNextAlarm = { nextAlarmTask?.let { editingTask = it } },
            onSwitchToClassicClock = onSwitchToClassicClock,
        )

        // Android 14-17 permission banner only when needed for armed nudges/alarms
        val needsNotif = (hasAnyAlarm || hasAnyNudge) && !hasNotifPerm
        val needsExact = hasAnyAlarm && !hasExactPerm
        val needsFsi = hasAnyAlarm && !hasFsiPerm
        if (needsNotif || needsExact || needsFsi) {
            JotPermissionBanner(
                needsNotif = needsNotif,
                needsExact = needsExact,
                needsFsi = needsFsi,
                onEnableClick = {
                    when {
                        needsNotif -> {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notifPromptAttempted) {
                                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                context.tryStartActivity(JotAlarmScheduler.notificationSettingsIntent(context))
                            }
                        }
                        needsFsi -> context.tryStartActivity(JotAlarmScheduler.fullScreenIntentSettingsIntent(context))
                        needsExact -> context.tryStartActivity(JotAlarmScheduler.exactAlarmSettingsIntent(context))
                    }
                },
            )
        }

        if (isUnfolded) {
            // Unfolded Z Fold 8 Ultra: 2-column command board across the fold
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Left column: Capture + Active Now/Today jots
                Column(
                    modifier = Modifier
                        .weight(1.1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    QuickCaptureCard(
                        nowMillis = nowTime,
                        twentyFourHours = twentyFourHours,
                        onAdd = { text, bucket, dueAt, tier ->
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            JotBoardRepository.addTask(
                                context = context,
                                text = text,
                                bucket = bucket,
                                pinned = bucket == JotBucket.Now && dueAt == null,
                                dueAt = dueAt,
                                alertTier = tier,
                            )
                        },
                    )

                    LazyColumn(
                        state = primaryListState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 8.dp),
                    ) {
                        if (nowAndTodayTasks.isEmpty() && scheduledTasks.isEmpty() && morningTasks.isEmpty()) {
                            item(key = "empty_left") {
                                JotEmptyBoardCard()
                            }
                        } else {
                            if (nowAndTodayTasks.isNotEmpty()) {
                                item(key = "hdr_now") {
                                    JotSectionLabel(
                                        title = "ON YOUR MIND",
                                        count = nowAndTodayTasks.size,
                                        accent = Color.White.copy(alpha = 0.78f),
                                    )
                                }
                                items(nowAndTodayTasks, key = { it.id }) { task ->
                                    JotTaskRow(
                                        task = task,
                                        nowMillis = nowTime,
                                        twentyFourHours = twentyFourHours,
                                        onComplete = { onToggleComplete(task) },
                                        onPin = { onTogglePin(task) },
                                        onEdit = { editingTask = task },
                                    )
                                }
                            } else {
                                item(key = "empty_active_hint") {
                                    JotSubtleHintCard("No unscheduled jots — capture anything quick above.")
                                }
                            }
                        }
                    }
                }

                // Right column: Armed Alarms & Due + Morning Wake-Up Queue + Done tray
                LazyColumn(
                    state = secondaryListState,
                    modifier = Modifier
                        .weight(0.9f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 8.dp),
                ) {
                    item(key = "hdr_alarms") {
                        JotSectionLabel(
                            title = "ALARMS & TIMED",
                            count = scheduledTasks.size,
                            accent = if (scheduledTasks.any { it.alertTier == JotAlertTier.Alarm }) AlarmCrimson else NudgeAmber,
                        )
                    }
                    if (scheduledTasks.isEmpty()) {
                        item(key = "empty_alarms") {
                            JotSubtleHintCard("Type \"in 2h\" or tap any task's bell to arm a full-screen alarm.")
                        }
                    } else {
                        items(scheduledTasks, key = { it.id }) { task ->
                            JotTaskRow(
                                task = task,
                                nowMillis = nowTime,
                                twentyFourHours = twentyFourHours,
                                onComplete = { onToggleComplete(task) },
                                onPin = { onTogglePin(task) },
                                onEdit = { editingTask = task },
                            )
                        }
                    }

                    item(key = "hdr_morning") {
                        Spacer(Modifier.height(4.dp))
                        JotSectionLabel(
                            title = "WAKE UP / MORNING",
                            count = morningTasks.size,
                            accent = MorningGold,
                        )
                    }
                    if (morningTasks.isEmpty()) {
                        item(key = "empty_morning") {
                            JotSubtleHintCard("Items tagged Morning stay front-and-center when you wake up.")
                        }
                    } else {
                        items(morningTasks, key = { it.id }) { task ->
                            JotTaskRow(
                                task = task,
                                nowMillis = nowTime,
                                twentyFourHours = twentyFourHours,
                                onComplete = { onToggleComplete(task) },
                                onPin = { onTogglePin(task) },
                                onEdit = { editingTask = task },
                            )
                        }
                    }

                    if (completedTasks.isNotEmpty()) {
                        item(key = "done_toggle") {
                            Spacer(Modifier.height(4.dp))
                            JotDoneHeaderRow(
                                count = completedTasks.size,
                                expanded = showDoneSection,
                                onToggle = { showDoneSection = !showDoneSection },
                                onClear = { JotBoardRepository.clearCompleted(context) },
                            )
                        }
                        if (showDoneSection) {
                            items(completedTasks, key = { "done_${it.id}" }) { task ->
                                JotCompletedRow(
                                    task = task,
                                    onRestore = { onToggleComplete(task) },
                                    onDelete = { onDeleteTask(task) },
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Cover Screen: tight, thumb-friendly single column
            QuickCaptureCard(
                nowMillis = nowTime,
                twentyFourHours = twentyFourHours,
                onAdd = { text, bucket, dueAt, tier ->
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    JotBoardRepository.addTask(
                        context = context,
                        text = text,
                        bucket = bucket,
                        pinned = bucket == JotBucket.Now && dueAt == null,
                        dueAt = dueAt,
                        alertTier = tier,
                    )
                },
            )

            LazyColumn(
                state = primaryListState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 8.dp),
            ) {
                if (activeTasks.isEmpty() && completedTasks.isEmpty()) {
                    item(key = "empty_cover") {
                        JotEmptyBoardCard()
                    }
                }

                if (scheduledTasks.isNotEmpty()) {
                    item(key = "cover_hdr_alarms") {
                        JotSectionLabel(
                            title = "ALARMS & TIMED",
                            count = scheduledTasks.size,
                            accent = if (scheduledTasks.any { it.alertTier == JotAlertTier.Alarm }) AlarmCrimson else NudgeAmber,
                        )
                    }
                    items(scheduledTasks, key = { it.id }) { task ->
                        JotTaskRow(
                            task = task,
                            nowMillis = nowTime,
                            twentyFourHours = twentyFourHours,
                            onComplete = { onToggleComplete(task) },
                            onPin = { onTogglePin(task) },
                            onEdit = { editingTask = task },
                        )
                    }
                }

                if (nowAndTodayTasks.isNotEmpty()) {
                    item(key = "cover_hdr_now") {
                        JotSectionLabel(
                            title = "ON YOUR MIND",
                            count = nowAndTodayTasks.size,
                            accent = Color.White.copy(alpha = 0.78f),
                        )
                    }
                    items(nowAndTodayTasks, key = { it.id }) { task ->
                        JotTaskRow(
                            task = task,
                            nowMillis = nowTime,
                            twentyFourHours = twentyFourHours,
                            onComplete = { onToggleComplete(task) },
                            onPin = { onTogglePin(task) },
                            onEdit = { editingTask = task },
                        )
                    }
                }

                if (morningTasks.isNotEmpty()) {
                    item(key = "cover_hdr_morning") {
                        JotSectionLabel(
                            title = "WAKE UP / MORNING",
                            count = morningTasks.size,
                            accent = MorningGold,
                        )
                    }
                    items(morningTasks, key = { it.id }) { task ->
                        JotTaskRow(
                            task = task,
                            nowMillis = nowTime,
                            twentyFourHours = twentyFourHours,
                            onComplete = { onToggleComplete(task) },
                            onPin = { onTogglePin(task) },
                            onEdit = { editingTask = task },
                        )
                    }
                }

                if (completedTasks.isNotEmpty()) {
                    item(key = "cover_done_toggle") {
                        JotDoneHeaderRow(
                            count = completedTasks.size,
                            expanded = showDoneSection,
                            onToggle = { showDoneSection = !showDoneSection },
                            onClear = { JotBoardRepository.clearCompleted(context) },
                        )
                    }
                    if (showDoneSection) {
                        items(completedTasks, key = { "done_${it.id}" }) { task ->
                            JotCompletedRow(
                                task = task,
                                onRestore = { onToggleComplete(task) },
                                onDelete = { onDeleteTask(task) },
                            )
                        }
                    }
                }
            }
        }
    }

    JotEditScheduleSheet(
        task = editingTask,
        nowMillis = nowTime,
        twentyFourHours = twentyFourHours,
        onDismiss = { editingTask = null },
        onSave = { updated ->
            JotBoardRepository.updateTask(context, updated)
            editingTask = null
        },
        onDelete = { task ->
            editingTask = null
            onDeleteTask(task)
        },
        onTestAlarm = { task ->
            editingTask = null
            JotAlarmScheduler.launchAlarmNowForTest(context, task)
        },
    )
}

@Composable
private fun JotBoardHeader(
    nowMillis: Long,
    twentyFourHours: Boolean,
    activeCount: Int,
    nextAlarmTask: JotTask?,
    completedCount: Int,
    showDoneSection: Boolean,
    onToggleShowDone: () -> Unit,
    onClearDone: () -> Unit,
    onOpenClockApp: () -> Unit,
    onTapNextAlarm: () -> Unit,
    onSwitchToClassicClock: () -> Unit,
) {
    val zone = remember { ZoneId.systemDefault() }
    val timeText = remember(nowMillis, twentyFourHours) {
        val fmt = DateTimeFormatter.ofPattern(if (twentyFourHours) "HH:mm" else "h:mm", Locale.getDefault())
        Instant.ofEpochMilli(nowMillis).atZone(zone).format(fmt)
    }
    val dateText = remember(nowMillis) {
        val fmt = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())
        Instant.ofEpochMilli(nowMillis).atZone(zone).format(fmt)
    }

    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = SmokedGlassBg,
        border = BorderStroke(1.dp, GlassBorder),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenClockApp)
                    .padding(end = 6.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = timeText,
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    text = dateText,
                    color = Color.White.copy(alpha = 0.64f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(bottom = 3.dp),
                    maxLines = 1,
                    softWrap = false,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (nextAlarmTask?.dueAt != null) {
                    val isFullAlarm = nextAlarmTask.alertTier == JotAlertTier.Alarm
                    val tint = if (isFullAlarm) AlarmCrimson else NudgeAmber
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(onClick = onTapNextAlarm),
                        shape = RoundedCornerShape(999.dp),
                        color = tint.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, tint.copy(alpha = 0.45f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                painter = painterResource(
                                    if (isFullAlarm) R.drawable.alarm_24px else R.drawable.notifications_24px
                                ),
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = JotTimeParser.formatShortTime(
                                    nextAlarmTask.dueAt,
                                    nowMillis,
                                    twentyFourHours = twentyFourHours,
                                ),
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.White.copy(alpha = 0.08f),
                    ) {
                        Text(
                            text = if (activeCount == 0) "Clear" else "$activeCount open",
                            color = Color.White.copy(alpha = 0.78f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }

                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.more_vert_24px),
                            contentDescription = "Board options",
                            tint = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        if (completedCount > 0) {
                            DropdownMenuItem(
                                text = { Text(if (showDoneSection) "Hide done ($completedCount)" else "Show done ($completedCount)") },
                                onClick = {
                                    menuExpanded = false
                                    onToggleShowDone()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Clear completed") },
                                onClick = {
                                    menuExpanded = false
                                    onClearDone()
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Open Clock & Alarms") },
                            onClick = {
                                menuExpanded = false
                                onOpenClockApp()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Switch to Classic Clock") },
                            onClick = {
                                menuExpanded = false
                                onSwitchToClassicClock()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun JotPermissionBanner(
    needsNotif: Boolean,
    needsExact: Boolean,
    needsFsi: Boolean,
    onEnableClick: () -> Unit,
) {
    val label = when {
        needsNotif -> "Allow notifications so Jot alarms & nudges can fire"
        needsFsi -> "Allow full-screen alarms so tasks wake your screen"
        else -> "Allow exact alarms so reminders bypass Doze mode"
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = NudgeAmber.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, NudgeAmber.copy(alpha = 0.42f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.warning_20px),
                contentDescription = null,
                tint = NudgeAmber,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label,
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 12.sp,
                lineHeight = 16.sp,
                modifier = Modifier.weight(1f),
            )
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onEnableClick),
                shape = RoundedCornerShape(10.dp),
                color = NudgeAmber,
            ) {
                Text(
                    text = "Enable",
                    color = Color(0xFF1A1204),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickCaptureCard(
    nowMillis: Long,
    twentyFourHours: Boolean,
    onAdd: (text: String, bucket: JotBucket, dueAt: Long?, tier: JotAlertTier) -> Unit,
) {
    var draft by remember { mutableStateOf("") }
    var focused by remember { mutableStateOf(false) }
    var manualDueAt by remember { mutableStateOf<Long?>(null) }
    var manualBucket by remember { mutableStateOf<JotBucket?>(null) }
    var manualTier by remember { mutableStateOf<JotAlertTier?>(null) }
    var timeDismissed by remember { mutableStateOf(false) }
    var showCustomTimePicker by remember { mutableStateOf(false) }

    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    BackHandler(enabled = focused) {
        focusManager.clearFocus()
        keyboard?.hide()
    }

    val parsed = remember(draft, nowMillis) { JotTimeParser.parse(draft, nowMillis) }
    val effectiveDueAt = if (timeDismissed) null else (manualDueAt ?: parsed.dueAt)
    val effectiveBucket = manualBucket ?: parsed.suggestedBucket
    val effectiveTier = when {
        effectiveDueAt == null -> JotAlertTier.Passive
        manualTier != null -> manualTier!!
        else -> parsed.suggestedTier.takeIf { it != JotAlertTier.Passive } ?: JotAlertTier.Nudge
    }

    fun submitDraft() {
        val clean = if (manualDueAt != null || timeDismissed) draft.trim() else parsed.cleanText.trim()
        if (clean.isEmpty()) return
        val finalDue = effectiveDueAt
        val finalTier = if (finalDue == null) JotAlertTier.Passive else effectiveTier
        onAdd(clean, effectiveBucket, finalDue, finalTier)
        draft = ""
        manualDueAt = null
        manualBucket = null
        manualTier = null
        timeDismissed = false
        focusManager.clearFocus()
        keyboard?.hide()
    }

    val controlsVisible = focused || draft.isNotBlank() || manualDueAt != null || manualBucket != null

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = SmokedGlassBg,
        border = BorderStroke(
            width = if (focused) 1.3.dp else 1.dp,
            color = if (effectiveTier == JotAlertTier.Alarm && effectiveDueAt != null) {
                AlarmCrimson.copy(alpha = 0.65f)
            } else if (focused) {
                Color.White.copy(alpha = 0.28f)
            } else {
                GlassBorder
            },
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    painter = painterResource(
                        when {
                            effectiveTier == JotAlertTier.Alarm && effectiveDueAt != null -> R.drawable.alarm_24px
                            effectiveDueAt != null -> R.drawable.notifications_24px
                            else -> R.drawable.add_24px
                        }
                    ),
                    contentDescription = null,
                    tint = when {
                        effectiveTier == JotAlertTier.Alarm && effectiveDueAt != null -> AlarmCrimson
                        effectiveDueAt != null -> NudgeAmber
                        else -> Color.White.copy(alpha = 0.65f)
                    },
                    modifier = Modifier.size(22.dp),
                )

                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (draft.isEmpty()) {
                        Text(
                            text = "Jot a thought… (\"in 2h\", \"8am !!\")",
                            color = Color.White.copy(alpha = 0.44f),
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = draft,
                        onValueChange = {
                            draft = it
                            if (it.isBlank()) timeDismissed = false
                        },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        cursorBrush = SolidColor(Color.White),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { submitDraft() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { focused = it.isFocused },
                    )
                }

                if (draft.isNotBlank()) {
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { submitDraft() },
                        shape = RoundedCornerShape(12.dp),
                        color = if (effectiveTier == JotAlertTier.Alarm && effectiveDueAt != null) {
                            AlarmCrimson
                        } else {
                            Color.White
                        },
                    ) {
                        Text(
                            text = if (effectiveTier == JotAlertTier.Alarm && effectiveDueAt != null) "Arm" else "Add",
                            color = if (effectiveTier == JotAlertTier.Alarm && effectiveDueAt != null) {
                                Color.White
                            } else {
                                Color(0xFF07090D)
                            },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            // Live detected/selected schedule summary pill (1-tap to cycle tier)
            if (effectiveDueAt != null) {
                val tierTint = if (effectiveTier == JotAlertTier.Alarm) AlarmCrimson else NudgeAmber
                val tierLabel = if (effectiveTier == JotAlertTier.Alarm) "FULL ALARM" else "NUDGE"
                val timeStr = JotTimeParser.formatShortTime(
                    effectiveDueAt,
                    nowMillis,
                    twentyFourHours = twentyFourHours,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                manualTier = if (effectiveTier == JotAlertTier.Alarm) {
                                    JotAlertTier.Nudge
                                } else {
                                    JotAlertTier.Alarm
                                }
                            },
                        shape = RoundedCornerShape(10.dp),
                        color = tierTint.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, tierTint.copy(alpha = 0.50f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                painter = painterResource(
                                    if (effectiveTier == JotAlertTier.Alarm) R.drawable.alarm_24px
                                    else R.drawable.notifications_24px
                                ),
                                contentDescription = null,
                                tint = tierTint,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "$tierLabel · $timeStr",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }

                    Text(
                        text = "tap to switch",
                        color = Color.White.copy(alpha = 0.42f),
                        fontSize = 11.sp,
                        maxLines = 1,
                        softWrap = false,
                    )

                    Spacer(Modifier.weight(1f))

                    Icon(
                        painter = painterResource(R.drawable.close_20px),
                        contentDescription = "Clear time",
                        tint = Color.White.copy(alpha = 0.55f),
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .clickable {
                                manualDueAt = null
                                manualTier = JotAlertTier.Passive
                                timeDismissed = true
                            },
                    )
                }
            }

            // Progressive disclosure: quick time chips + 3-tier escalation selector
            AnimatedVisibility(
                visible = controlsVisible,
                enter = fadeIn(tween(80)) + expandVertically(tween(115, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(65)) + shrinkVertically(tween(90, easing = FastOutSlowInEasing)),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    // Row 1: Quick time presets (no truncation, evenly weighted!)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        QuickChip(
                            label = "+15m",
                            selected = false,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                timeDismissed = false
                                manualDueAt = System.currentTimeMillis() + 15 * 60_000L
                                manualBucket = JotBucket.Now
                                if (manualTier == null || manualTier == JotAlertTier.Passive) {
                                    manualTier = JotAlertTier.Alarm
                                }
                            },
                        )
                        QuickChip(
                            label = "+1h",
                            selected = false,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                timeDismissed = false
                                manualDueAt = System.currentTimeMillis() + 60 * 60_000L
                                manualBucket = JotBucket.Now
                                if (manualTier == null || manualTier == JotAlertTier.Passive) {
                                    manualTier = JotAlertTier.Alarm
                                }
                            },
                        )
                        QuickChip(
                            label = "+3h",
                            selected = false,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                timeDismissed = false
                                manualDueAt = System.currentTimeMillis() + 180 * 60_000L
                                manualBucket = JotBucket.Today
                                if (manualTier == null || manualTier == JotAlertTier.Passive) {
                                    manualTier = JotAlertTier.Nudge
                                }
                            },
                        )
                        QuickChip(
                            label = "Morning",
                            selected = effectiveBucket == JotBucket.Morning,
                            accent = MorningGold,
                            modifier = Modifier.weight(1.25f),
                            onClick = {
                                timeDismissed = false
                                manualBucket = JotBucket.Morning
                                manualDueAt = JotTimeParser.nextMorningMillis()
                                if (manualTier == null || manualTier == JotAlertTier.Passive) {
                                    manualTier = JotAlertTier.Alarm
                                }
                            },
                        )
                        QuickChip(
                            label = "Time",
                            selected = false,
                            modifier = Modifier.weight(1f),
                            onClick = { showCustomTimePicker = true },
                        )
                    }

                    // Row 2: 3-tier alerting hierarchy
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        TierChip(
                            label = "Board",
                            selected = effectiveTier == JotAlertTier.Passive || effectiveDueAt == null,
                            accent = Color.White,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                manualTier = JotAlertTier.Passive
                                manualDueAt = null
                                timeDismissed = true
                            },
                        )
                        TierChip(
                            label = "Nudge",
                            selected = effectiveTier == JotAlertTier.Nudge && effectiveDueAt != null,
                            accent = NudgeAmber,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                timeDismissed = false
                                if (effectiveDueAt == null) {
                                    manualDueAt = System.currentTimeMillis() + 60 * 60_000L
                                }
                                manualTier = JotAlertTier.Nudge
                            },
                        )
                        TierChip(
                            label = "Full Alarm",
                            selected = effectiveTier == JotAlertTier.Alarm && effectiveDueAt != null,
                            accent = AlarmCrimson,
                            modifier = Modifier.weight(1.2f),
                            onClick = {
                                timeDismissed = false
                                if (effectiveDueAt == null) {
                                    manualDueAt = System.currentTimeMillis() + 60 * 60_000L
                                }
                                manualTier = JotAlertTier.Alarm
                            },
                        )
                    }
                }
            }
        }
    }

    if (showCustomTimePicker) {
        JotCustomTimePickerDialog(
            initialMillis = effectiveDueAt ?: (System.currentTimeMillis() + 30 * 60_000L),
            twentyFourHours = twentyFourHours,
            onDismiss = { showCustomTimePicker = false },
            onConfirm = { pickedMillis ->
                timeDismissed = false
                manualDueAt = pickedMillis
                if (manualTier == null || manualTier == JotAlertTier.Passive) {
                    manualTier = JotAlertTier.Alarm
                }
                showCustomTimePicker = false
            },
        )
    }
}

@Composable
private fun QuickChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = Color.White,
) {
    Surface(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) accent.copy(alpha = 0.20f) else SmokedChipBg,
        border = BorderStroke(
            1.dp,
            if (selected) accent.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.10f),
        ),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
            Text(
                text = label,
                color = if (selected) accent else Color.White.copy(alpha = 0.84f),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun TierChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .height(32.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) accent.copy(alpha = 0.22f) else Color.Transparent,
        border = BorderStroke(
            1.dp,
            if (selected) accent.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.12f),
        ),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
            Text(
                text = label,
                color = if (selected) accent else Color.White.copy(alpha = 0.56f),
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun JotSectionLabel(
    title: String,
    count: Int,
    accent: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .background(accent, CircleShape)
        )
        Text(
            text = title,
            color = accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.9.sp,
            maxLines = 1,
            softWrap = false,
        )
        if (count > 0) {
            Text(
                text = "$count",
                color = Color.White.copy(alpha = 0.45f),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun JotTaskRow(
    task: JotTask,
    nowMillis: Long,
    twentyFourHours: Boolean,
    onComplete: () -> Unit,
    onPin: () -> Unit,
    onEdit: () -> Unit,
) {
    val isOverdue = task.dueAt != null && task.dueAt < nowMillis - 60_000L
    val isFullAlarm = task.alertTier == JotAlertTier.Alarm && task.dueAt != null
    val isNudge = task.alertTier == JotAlertTier.Nudge && task.dueAt != null

    val accentColor = when {
        isOverdue || isFullAlarm -> AlarmCrimson
        isNudge -> NudgeAmber
        task.bucket == JotBucket.Morning -> MorningGold
        else -> Color.Transparent
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onEdit),
        shape = RoundedCornerShape(16.dp),
        color = if (isOverdue) Color(0xFF1B0B0D).copy(alpha = 0.88f) else SmokedCardBg,
        border = BorderStroke(
            width = if (isFullAlarm || isOverdue) 1.1.dp else 1.dp,
            color = if (accentColor != Color.Transparent) accentColor.copy(alpha = 0.40f) else GlassBorder,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Left complete button (big 42dp target)
            IconButton(
                onClick = onComplete,
                modifier = Modifier.size(42.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.circle_24px),
                    contentDescription = "Mark done",
                    tint = if (accentColor != Color.Transparent) accentColor.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.48f),
                    modifier = Modifier.size(22.dp),
                )
            }

            // Center text + metadata
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = task.text,
                    color = Color.White,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (task.dueAt != null) {
                        val timeText = JotTimeParser.formatShortTime(
                            task.dueAt,
                            nowMillis,
                            twentyFourHours = twentyFourHours,
                        )
                        val relText = JotTimeParser.formatRelativeDue(task.dueAt, nowMillis)
                        val badgeColor = if (isFullAlarm || isOverdue) AlarmCrimson else NudgeAmber
                        Text(
                            text = if (isFullAlarm) "ALARM · $timeText · $relText" else "$timeText · $relText",
                            color = badgeColor,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        val prefix = if (task.bucket == JotBucket.Morning) "Morning · " else ""
                        Text(
                            text = prefix + JotTimeParser.formatAge(task.createdAt, nowMillis),
                            color = if (task.bucket == JotBucket.Morning) {
                                MorningGold.copy(alpha = 0.78f)
                            } else {
                                Color.White.copy(alpha = 0.45f)
                            },
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Normal,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            // Right quick actions: 1-tap Alarm bell + Pin star
            IconButton(
                onClick = onEdit,
                modifier = Modifier.size(38.dp),
            ) {
                Icon(
                    painter = painterResource(
                        if (isFullAlarm) R.drawable.alarm_24px else R.drawable.notifications_24px
                    ),
                    contentDescription = "Set alarm or reminder",
                    tint = when {
                        isFullAlarm -> AlarmCrimson
                        isNudge -> NudgeAmber
                        else -> Color.White.copy(alpha = 0.36f)
                    },
                    modifier = Modifier.size(20.dp),
                )
            }

            IconButton(
                onClick = onPin,
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    painter = painterResource(
                        if (task.pinned) R.drawable.star_20px_filled else R.drawable.star_20px
                    ),
                    contentDescription = if (task.pinned) "Unpin" else "Pin to top",
                    tint = if (task.pinned) MorningGold else Color.White.copy(alpha = 0.28f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun JotDoneHeaderRow(
    count: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
    onClear: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onToggle)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                painter = painterResource(
                    if (expanded) R.drawable.keyboard_arrow_up_24px else R.drawable.keyboard_arrow_down_24px
                ),
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.56f),
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = "DONE ($count)",
                color = DoneMint.copy(alpha = 0.78f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
            )
        }
        if (expanded) {
            Text(
                text = "Clear all",
                color = Color.White.copy(alpha = 0.54f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onClear)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun JotCompletedRow(
    task: JotTask,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF07090D).copy(alpha = 0.56f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.06f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onRestore, modifier = Modifier.size(36.dp)) {
                Icon(
                    painter = painterResource(R.drawable.check_circle_24px_filled),
                    contentDescription = "Undo done",
                    tint = DoneMint.copy(alpha = 0.78f),
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(
                text = task.text,
                color = Color.White.copy(alpha = 0.45f),
                fontSize = 14.sp,
                textDecoration = TextDecoration.LineThrough,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp),
            )
            IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                Icon(
                    painter = painterResource(R.drawable.delete_24px),
                    contentDescription = "Delete",
                    tint = Color.White.copy(alpha = 0.35f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun JotEmptyBoardCard() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = SmokedCardBg,
        border = BorderStroke(1.dp, GlassBorder),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "Clear head. Zero noise.",
                color = Color.White.copy(alpha = 0.90f),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Jot anything you need in the next few hours or first thing after you wake up. Try \"Call Rohit in 2h\" or \"Take meds 8am !!\" to arm a full-screen alarm.",
                color = Color.White.copy(alpha = 0.56f),
                fontSize = 13.sp,
                lineHeight = 19.sp,
            )
        }
    }
}

@Composable
private fun JotSubtleHintCard(text: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF07090D).copy(alpha = 0.52f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.06f)),
    ) {
        Text(
            text = text,
            color = Color.White.copy(alpha = 0.46f),
            fontSize = 12.5.sp,
            lineHeight = 17.sp,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun JotEditScheduleSheet(
    task: JotTask?,
    nowMillis: Long,
    twentyFourHours: Boolean,
    onDismiss: () -> Unit,
    onSave: (JotTask) -> Unit,
    onDelete: (JotTask) -> Unit,
    onTestAlarm: (JotTask) -> Unit,
) {
    DismissableBottomSheet(
        state = task,
        expanded = { it != null },
        onDismissRequest = onDismiss,
    ) { currentTask ->
        currentTask ?: return@DismissableBottomSheet

        var text by remember(currentTask.id) { mutableStateOf(currentTask.text) }
        var bucket by remember(currentTask.id) { mutableStateOf(currentTask.bucket) }
        var dueAt by remember(currentTask.id) { mutableStateOf(currentTask.dueAt) }
        var alertTier by remember(currentTask.id) { mutableStateOf(currentTask.alertTier) }
        var pinned by remember(currentTask.id) { mutableStateOf(currentTask.pinned) }
        var showTimePicker by remember(currentTask.id) { mutableStateOf(false) }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Edit Jot & Alarm",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )

            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("What needs to stay on your mind?") },
                maxLines = 3,
                shape = RoundedCornerShape(14.dp),
            )

            // Bucket row
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Horizon",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SheetSelectChip(
                        label = "Now",
                        selected = bucket == JotBucket.Now,
                        modifier = Modifier.weight(1f),
                        onClick = { bucket = JotBucket.Now },
                    )
                    SheetSelectChip(
                        label = "Later Today",
                        selected = bucket == JotBucket.Today,
                        modifier = Modifier.weight(1f),
                        onClick = { bucket = JotBucket.Today },
                    )
                    SheetSelectChip(
                        label = "Wake Up / AM",
                        selected = bucket == JotBucket.Morning,
                        modifier = Modifier.weight(1.1f),
                        onClick = { bucket = JotBucket.Morning },
                    )
                }
            }

            // Escalation tier
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Alert Level",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SheetSelectChip(
                        label = "Board Only",
                        selected = alertTier == JotAlertTier.Passive || dueAt == null,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            alertTier = JotAlertTier.Passive
                            dueAt = null
                        },
                    )
                    SheetSelectChip(
                        label = "Nudge",
                        selected = alertTier == JotAlertTier.Nudge && dueAt != null,
                        accent = NudgeAmber,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (dueAt == null) dueAt = System.currentTimeMillis() + 60 * 60_000L
                            alertTier = JotAlertTier.Nudge
                        },
                    )
                    SheetSelectChip(
                        label = "Full Alarm",
                        selected = alertTier == JotAlertTier.Alarm && dueAt != null,
                        accent = AlarmCrimson,
                        modifier = Modifier.weight(1.1f),
                        onClick = {
                            if (dueAt == null) dueAt = System.currentTimeMillis() + 60 * 60_000L
                            alertTier = JotAlertTier.Alarm
                        },
                    )
                }
            }

            // Quick time presets
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val dueSummary = dueAt?.let {
                    JotTimeParser.formatShortTime(it, nowMillis, twentyFourHours = twentyFourHours) +
                        " (${JotTimeParser.formatRelativeDue(it, nowMillis)})"
                } ?: "No timer set"
                Text(
                    text = "Trigger Time · $dueSummary",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SheetSelectChip(
                        label = "+15m",
                        selected = false,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            dueAt = System.currentTimeMillis() + 15 * 60_000L
                            if (alertTier == JotAlertTier.Passive) alertTier = JotAlertTier.Alarm
                        },
                    )
                    SheetSelectChip(
                        label = "+30m",
                        selected = false,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            dueAt = System.currentTimeMillis() + 30 * 60_000L
                            if (alertTier == JotAlertTier.Passive) alertTier = JotAlertTier.Alarm
                        },
                    )
                    SheetSelectChip(
                        label = "+1h",
                        selected = false,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            dueAt = System.currentTimeMillis() + 60 * 60_000L
                            if (alertTier == JotAlertTier.Passive) alertTier = JotAlertTier.Alarm
                        },
                    )
                    SheetSelectChip(
                        label = "+3h",
                        selected = false,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            dueAt = System.currentTimeMillis() + 180 * 60_000L
                            if (alertTier == JotAlertTier.Passive) alertTier = JotAlertTier.Alarm
                        },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SheetSelectChip(
                        label = "Tonight 9 PM",
                        selected = false,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            dueAt = JotTimeParser.tonightMillis()
                            bucket = JotBucket.Today
                            if (alertTier == JotAlertTier.Passive) alertTier = JotAlertTier.Alarm
                        },
                    )
                    SheetSelectChip(
                        label = "Morning 8 AM",
                        selected = false,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            dueAt = JotTimeParser.nextMorningMillis()
                            bucket = JotBucket.Morning
                            if (alertTier == JotAlertTier.Passive) alertTier = JotAlertTier.Alarm
                        },
                    )
                    SheetSelectChip(
                        label = "Pick Time",
                        selected = false,
                        modifier = Modifier.weight(0.95f),
                        onClick = { showTimePicker = true },
                    )
                }
            }

            // Test full-screen alarm preview button
            OutlinedButton(
                onClick = {
                    val previewTask = currentTask.copy(
                        text = text.trim().ifBlank { currentTask.text },
                        alertTier = JotAlertTier.Alarm,
                    )
                    onTestAlarm(previewTask)
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.alarm_24px),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("Preview Full-Screen Alarm Now")
            }

            // Delete & Save row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = { onDelete(currentTask) },
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(0.85f),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.delete_24px),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Delete")
                }

                Button(
                    onClick = {
                        val trimmed = text.trim()
                        if (trimmed.isNotEmpty()) {
                            onSave(
                                currentTask.copy(
                                    text = trimmed,
                                    bucket = bucket,
                                    pinned = pinned,
                                    dueAt = dueAt,
                                    alertTier = if (dueAt == null) JotAlertTier.Passive else alertTier,
                                )
                            )
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1.3f),
                ) {
                    Text("Save")
                }
            }
        }

        if (showTimePicker) {
            JotCustomTimePickerDialog(
                initialMillis = dueAt ?: (System.currentTimeMillis() + 30 * 60_000L),
                twentyFourHours = twentyFourHours,
                onDismiss = { showTimePicker = false },
                onConfirm = { pickedMillis ->
                    dueAt = pickedMillis
                    if (alertTier == JotAlertTier.Passive) alertTier = JotAlertTier.Alarm
                    showTimePicker = false
                },
            )
        }
    }
}

@Composable
private fun SheetSelectChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color? = null,
) {
    val activeColor = accent ?: MaterialTheme.colorScheme.primary
    Surface(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) activeColor.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            1.dp,
            if (selected) activeColor else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
            Text(
                text = label,
                color = if (selected) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun JotCustomTimePickerDialog(
    initialMillis: Long,
    twentyFourHours: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
) {
    val zone = remember { ZoneId.systemDefault() }
    val initialZdt = remember(initialMillis) { Instant.ofEpochMilli(initialMillis).atZone(zone) }
    val pickerState = rememberTimePickerState(
        initialHour = initialZdt.hour,
        initialMinute = initialZdt.minute,
        is24Hour = twentyFourHours,
    )
    var tomorrow by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Set Alarm Time") },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SheetSelectChip(
                        label = "Today",
                        selected = !tomorrow,
                        modifier = Modifier.weight(1f),
                        onClick = { tomorrow = false },
                    )
                    SheetSelectChip(
                        label = "Tomorrow",
                        selected = tomorrow,
                        modifier = Modifier.weight(1f),
                        onClick = { tomorrow = true },
                    )
                }
                TimePicker(state = pickerState)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val millis = JotTimeParser.customTimeMillis(
                        hour24 = pickerState.hour,
                        minute = pickerState.minute,
                        tomorrow = tomorrow,
                    )
                    onConfirm(millis)
                }
            ) {
                Text("Set Time")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
