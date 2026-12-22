package de.mm20.launcher2.ui.launcher.jot

import android.Manifest
import android.app.Activity
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import de.mm20.launcher2.ktx.tryStartActivity
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.base.LocalTime
import de.mm20.launcher2.ui.locals.LocalFoldableSettings
import de.mm20.launcher2.ui.locals.LocalIsUnfolded
import de.mm20.launcher2.ui.locals.LocalSnackbarHostState
import de.mm20.launcher2.ui.locals.LocalTimeFormat
import de.mm20.launcher2.ui.utils.isTwentyFourHours
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The home screen's notes and reminders board.
 *
 * Laid out for thumbs: the clock rests at the top as plain type on the wallpaper, while the
 * capture bar is pinned to the bottom edge, right above the dock, and the jots stack upwards
 * from it. Nothing is drawn for an empty section, so an empty board is just the clock, the
 * wallpaper and one input line.
 *
 * Folded, everything is one column. Unfolded, timed jots (Scheduled, Morning) take the left
 * column and untimed ones (Today, Done) the right; a column without jots stays empty.
 *
 * @param onScrollAtTopChanged reports whether the lists are at rest (not scrolled), which the
 * launcher needs to tell a swipe down on the board from a swipe down to search.
 * @param onCaptureFocusChanged reports whether the capture bar is being typed into, so the
 * host can get the dock out of the way of the keyboard.
 */
@Composable
fun JotBoard(
    modifier: Modifier = Modifier,
    showClock: Boolean = false,
    onToggleShowClock: ((Boolean) -> Unit)? = null,
    onOpenClockApp: () -> Unit,
    onSwitchToClassicClock: () -> Unit,
    onScrollAtTopChanged: ((Boolean) -> Unit)? = null,
    onCaptureFocusChanged: ((Boolean) -> Unit)? = null,
) {
    val context = LocalContext.current
    val isUnfolded = LocalIsUnfolded.current
    val hingeMargin = LocalFoldableSettings.current.unfoldedHingeMargin
    val twentyFourHours = LocalTimeFormat.current.isTwentyFourHours(context)
    val haptics = LocalHapticFeedback.current
    val snackbar = LocalSnackbarHostState.current
    val scope = rememberCoroutineScope()

    val minute = remember { mutableLongStateOf(floorToMinute(System.currentTimeMillis())) }
    JotMinuteTicker(minute)
    val nowMillis = minute.longValue

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            JotBoardRepository.ensureLoaded(context)
            JotAlarmScheduler.ensureChannels(context)
        }
    }

    val controller = remember(context, scope, haptics, snackbar) {
        JotBoardController(context.applicationContext, scope, haptics, snackbar)
    }
    DisposableEffect(controller) {
        onDispose { controller.flushPendingCompletions() }
    }

    val tasks by JotBoardRepository.tasks.collectAsState()
    val archivedTasks by JotArchive.tasks.collectAsState()
    val model = remember(tasks, nowMillis) { JotBoardModel.from(tasks, nowMillis) }
    val showDone = controller.showDone

    // The right-hand list when unfolded, the only list when folded.
    val mainListState = rememberLazyListState()
    val timedListState = rememberLazyListState()

    // "At top" for the launcher means "nothing here is scrolled, a swipe down may open search".
    // The lists are anchored at the bottom, so that is their resting position: scroll offset
    // zero, which is always the case while the jots fit on screen. A swipe that starts on an
    // overflowing list scrolls the list; a swipe anywhere else on the board opens search.
    val currentOnScrollAtTopChanged by rememberUpdatedState(onScrollAtTopChanged)
    val atRest by remember(isUnfolded) {
        derivedStateOf {
            !mainListState.canScrollBackward && (!isUnfolded || !timedListState.canScrollBackward)
        }
    }
    LaunchedEffect(atRest) {
        currentOnScrollAtTopChanged?.invoke(atRest)
    }
    DisposableEffect(Unit) {
        onDispose { currentOnScrollAtTopChanged?.invoke(true) }
    }

    // Coming back to the home screen always finds the board at rest, newest jots by the thumb,
    // and therefore never with swipe-to-search held back by a list left scrolled.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                mainListState.requestScrollToItem(0)
                timedListState.requestScrollToItem(0)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = if (isUnfolded) 28.dp else 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (showClock) {
            JotBoardHeader(
                nowMillis = nowMillis,
                twentyFourHours = twentyFourHours,
                large = isUnfolded,
                nextAlert = model.nextAlert,
                completedCount = model.completed.size,
                upcomingCount = model.upcoming.size,
                archivedCount = archivedTasks.size,
                showDone = showDone,
                showClock = true,
                onToggleShowClock = onToggleShowClock,
                onOpenClockApp = onOpenClockApp,
                onOpenNextAlert = { model.nextAlert?.let(controller::edit) },
                onOpenUpcoming = { controller.openArchive(JotVaultTab.Upcoming) },
                onOpenArchive = { controller.openArchive(JotVaultTab.Archived) },
                onToggleShowDone = controller::toggleShowDone,
                onClearDone = controller::clearDone,
                onSwitchToClassicClock = onSwitchToClassicClock,
                modifier = if (isUnfolded) Modifier.widthIn(max = 760.dp) else Modifier,
            )
        }

        if (isUnfolded) {
            val timedRows = remember(model) { model.rows(JotColumn.Timed, showDone = false) }
            val untimedRows = remember(model, showDone, timedRows) {
                model.rows(
                    column = JotColumn.Untimed,
                    showDone = showDone,
                    alwaysLabelToday = timedRows.isNotEmpty(),
                )
            }
            val useTwoColumns = timedRows.isNotEmpty() && untimedRows.isNotEmpty()
            if (useTwoColumns) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(max = 760.dp)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(if (hingeMargin) 24.dp else 16.dp),
                ) {
                    JotTaskList(
                        rows = timedRows,
                        state = timedListState,
                        nowMillis = nowMillis,
                        twentyFourHours = twentyFourHours,
                        controller = controller,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                    JotTaskList(
                        rows = untimedRows,
                        state = mainListState,
                        nowMillis = nowMillis,
                        twentyFourHours = twentyFourHours,
                        controller = controller,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
            } else {
                // When only one category has items, center them on the exact same width rail as
                // the capture bar, dock, and Google bar instead of hanging off one side of the fold.
                val singleRows = remember(model, showDone) { model.rows(JotColumn.All, showDone) }
                JotTaskList(
                    rows = singleRows,
                    state = mainListState,
                    nowMillis = nowMillis,
                    twentyFourHours = twentyFourHours,
                    controller = controller,
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(max = 620.dp)
                        .fillMaxWidth(),
                )
            }
        } else {
            val rows = remember(model, showDone) { model.rows(JotColumn.All, showDone) }
            JotTaskList(
                rows = rows,
                state = mainListState,
                nowMillis = nowMillis,
                twentyFourHours = twentyFourHours,
                controller = controller,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            )
        }

        JotPermissionGate(
            needsNotifications = model.hasArmedAlarm || model.hasArmedNudge,
            needsAlarmAccess = model.hasArmedAlarm,
            modifier = Modifier
                .then(if (isUnfolded) Modifier.widthIn(max = 620.dp) else Modifier)
                .padding(bottom = 8.dp),
        )

        JotCaptureBar(
            nowMillis = nowMillis,
            twentyFourHours = twentyFourHours,
            onAdd = controller::add,
            onFocusChanged = { onCaptureFocusChanged?.invoke(it) },
            trailingIdleAction = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    JotArchiveIconButton(
                        upcomingCount = model.upcoming.size,
                        archivedCount = archivedTasks.size,
                        onClick = { controller.openArchive() },
                    )
                    if (!showClock) {
                        JotBoardMenu(
                            completedCount = model.completed.size,
                            upcomingCount = model.upcoming.size,
                            archivedCount = archivedTasks.size,
                            showDone = showDone,
                            showClock = false,
                            onToggleShowClock = onToggleShowClock,
                            onOpenUpcoming = { controller.openArchive(JotVaultTab.Upcoming) },
                            onOpenArchive = { controller.openArchive(JotVaultTab.Archived) },
                            onToggleShowDone = controller::toggleShowDone,
                            onClearDone = controller::clearDone,
                            onOpenClockApp = onOpenClockApp,
                            onSwitchToClassicClock = onSwitchToClassicClock,
                        )
                    }
                }
            },
            modifier = Modifier
                .then(if (isUnfolded) Modifier.widthIn(max = 620.dp) else Modifier)
                .padding(top = 6.dp, bottom = 10.dp),
        )
    }

    JotEditSheet(
        task = controller.editingTask,
        nowMillis = nowMillis,
        twentyFourHours = twentyFourHours,
        onDismiss = controller::dismissEdit,
        onSave = controller::save,
        onDelete = controller::delete,
        onArchive = controller::archive,
        onPreviewAlarm = controller::previewAlarm,
    )

    JotArchiveSheet(
        expanded = controller.archiveSheetOpen,
        upcomingTasks = model.upcoming,
        archivedTasks = archivedTasks,
        initialTab = controller.archiveInitialTab,
        nowMillis = nowMillis,
        twentyFourHours = twentyFourHours,
        onDismiss = controller::closeArchive,
        onEditUpcoming = controller::editFromVault,
        onDeleteUpcoming = controller::delete,
        onUnarchive = controller::unarchive,
        onDelete = controller::deleteArchived,
    )

    val worldTimeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val picked = JotWorldClockBridge.parsePickTimeResult(result.data)
            if (picked != null) {
                controller.confirmWorldTimePick(picked)
            } else {
                controller.dismissWorldTimePick()
            }
        } else {
            controller.dismissWorldTimePick()
        }
    }

    val pendingWorldPick = controller.worldTimePickRequest
    LaunchedEffect(pendingWorldPick) {
        val req = pendingWorldPick ?: return@LaunchedEffect
        val intent = JotWorldClockBridge.buildPickTimeIntent(
            initialEpochMs = req.initialMillis,
            initialZoneId = req.initialZoneId,
            promptText = req.promptText,
        )
        try {
            worldTimeLauncher.launch(intent)
        } catch (_: Exception) {
            controller.dismissWorldTimePick()
        }
    }

    controller.timePickRequest?.let { request ->
        JotTimePickerDialog(
            initialMillis = request.initialMillis,
            twentyFourHours = twentyFourHours,
            onDismiss = controller::dismissTimePick,
            onConfirm = controller::confirmTimePick,
        )
    }
}

private fun floorToMinute(millis: Long): Long = millis - millis % 60_000L

@Composable
private fun JotArchiveIconButton(
    upcomingCount: Int,
    archivedCount: Int,
    onClick: () -> Unit,
) {
    val totalCount = upcomingCount + archivedCount
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                role = Role.Button,
                onClickLabel = when {
                    upcomingCount > 0 -> "Open upcoming and archive ($upcomingCount upcoming)"
                    archivedCount > 0 -> "Open archive ($archivedCount)"
                    else -> "Open upcoming and archive"
                },
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.sticky_note_2_24px),
            contentDescription = "Upcoming and archive",
            tint = if (totalCount > 0) JotColors.Ink.copy(alpha = 0.86f) else JotColors.InkFaint,
            modifier = Modifier.size(21.dp),
        )
        if (totalCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 11.dp, end = 11.dp)
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (upcomingCount > 0) JotColors.Nudge else JotColors.Archive),
            )
        }
    }
}

/**
 * The launcher's clock ticks every second. This is the only thing on the board that listens to
 * it; everything else reads [minute], which changes once a minute.
 */
@Composable
private fun JotMinuteTicker(minute: MutableLongState) {
    val floored = floorToMinute(LocalTime.current)
    SideEffect {
        if (minute.longValue != floored) minute.longValue = floored
    }
}

/**
 * Checks, every time the launcher resumes, whether the armed reminders can actually fire, and
 * shows a one-line banner for the first permission that is missing. Renders nothing otherwise.
 */
@Composable
private fun JotPermissionGate(
    needsNotifications: Boolean,
    needsAlarmAccess: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!needsNotifications && !needsAlarmAccess) return

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var permissionVersion by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permissionVersion++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var promptedOnce by remember { mutableStateOf(false) }
    val notificationPrompt = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        permissionVersion++
        // The system stops showing the prompt after a denial; fall back to settings from then on.
        if (!granted && promptedOnce) {
            context.tryStartActivity(JotAlarmScheduler.notificationSettingsIntent(context))
        }
        promptedOnce = true
    }

    val missingNotifications = needsNotifications &&
        remember(permissionVersion) { !JotAlarmScheduler.hasNotificationPermission(context) }
    val missingFullScreen = needsAlarmAccess &&
        remember(permissionVersion) { !JotAlarmScheduler.canUseFullScreenIntent(context) }
    val missingExactAlarms = needsAlarmAccess &&
        remember(permissionVersion) { !JotAlarmScheduler.canScheduleExactAlarms(context) }

    val label = when {
        missingNotifications -> "Notifications are off"
        missingFullScreen -> "Full-screen alarms are off"
        missingExactAlarms -> "Exact alarms are off"
        else -> return
    }

    JotPermissionBanner(
        label = label,
        modifier = modifier,
        onAllow = {
            when {
                missingNotifications -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !promptedOnce) {
                        notificationPrompt.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        context.tryStartActivity(
                            JotAlarmScheduler.notificationSettingsIntent(context)
                        )
                    }
                }

                missingFullScreen -> context.tryStartActivity(
                    JotAlarmScheduler.fullScreenIntentSettingsIntent(context)
                )

                else -> context.tryStartActivity(
                    JotAlarmScheduler.exactAlarmSettingsIntent(context)
                )
            }
        },
    )
}
