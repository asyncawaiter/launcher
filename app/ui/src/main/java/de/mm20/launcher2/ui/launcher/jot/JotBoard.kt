package de.mm20.launcher2.ui.launcher.jot

import android.Manifest
import android.app.Activity
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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

private val UNFOLDED_MAX_WIDTH = 704.dp

/**
 * The home screen's notes and reminders board (Direction C — Clock First, Refined).
 *
 * - **Cover:** Upper glass slab holds fixed Pinned jots + scrollable Today/Morning/Done rows;
 *   lower glass slab houses the compact linear timeline rail (next 3 alerts always visible, with
 *   a `"N more this week"` expand rail when 5+ alerts are armed) paired with the inset `New jot`
 *   capture field. On quiet days with zero timed jots, the timeline disappears cleanly and only
 *   the standalone capture bar sits above the dock.
 * - **Unfolded:** Unified `704dp` width matching the dock, hinge-aware two-page split with a
 *   shared top/bottom alignment: Left page = linear timeline rail with a large clock headline on
 *   the spine, Right page = Pinned/Today/Done slab. Tapping any jot opens the inline dark-glass
 *   editor on the **opposite** page so the jot stays highlighted and visible.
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
    homeSearchBar: (@Composable () -> Unit)? = null,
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

    // Keep the Unfolded two-page split stable if the user finishes/clears the last timed jot
    // mid-session; reset on ON_STOP so the next quiet visit centers cleanly.
    var holdEmptyTimedPage by remember { mutableStateOf(false) }
    LaunchedEffect(model.timed.isNotEmpty()) {
        if (model.timed.isNotEmpty()) holdEmptyTimedPage = true
    }

    // Auto-collapse Cover timeline if the timed count drops below the fold threshold (5).
    LaunchedEffect(model.timed.size) {
        if (model.timed.size < 5 && controller.timelineExpanded) {
            controller.updateTimelineExpanded(false)
        }
    }

    // Back button dismisses inline opposite-page editor on Unfolded.
    BackHandler(enabled = isUnfolded && controller.editingTask != null) {
        controller.dismissEdit()
    }

    val mainListState = rememberLazyListState()
    val timedListState = rememberLazyListState()

    val currentOnScrollAtTopChanged by rememberUpdatedState(onScrollAtTopChanged)
    val atRest by remember(isUnfolded, controller.timelineExpanded) {
        derivedStateOf {
            val mainAtRest = !mainListState.canScrollBackward
            val timedAtRest = (!isUnfolded && !controller.timelineExpanded) || !timedListState.canScrollBackward
            mainAtRest && timedAtRest
        }
    }
    LaunchedEffect(atRest) {
        currentOnScrollAtTopChanged?.invoke(atRest)
    }
    DisposableEffect(Unit) {
        onDispose { currentOnScrollAtTopChanged?.invoke(true) }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> JotSyncEngine.syncOnResume(context)
                Lifecycle.Event.ON_STOP -> {
                    mainListState.requestScrollToItem(0)
                    timedListState.requestScrollToItem(0)
                    if (model.timed.isEmpty()) holdEmptyTimedPage = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val captureTrailingAction: @Composable () -> Unit = {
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
                onOpenNextAlert = { model.nextAlert?.let { controller.edit(it, fromTimed = true) } },
                onOpenUpcoming = { controller.openArchive(JotVaultTab.Upcoming) },
                onOpenArchive = { controller.openArchive(JotVaultTab.Archived) },
                onToggleShowDone = controller::toggleShowDone,
                onClearDone = controller::clearDone,
                onSwitchToClassicClock = onSwitchToClassicClock,
                modifier = if (isUnfolded) Modifier.widthIn(max = UNFOLDED_MAX_WIDTH) else Modifier,
            )
        }

        if (isUnfolded) {
            val editingTask = controller.editingTask
            val hasUntimed = model.untimedPinned.isNotEmpty() || model.morning.isNotEmpty() ||
                model.today.isNotEmpty() || model.completed.isNotEmpty()
            val showLeftPane = model.timed.isNotEmpty() || holdEmptyTimedPage ||
                (editingTask != null && !controller.editingFromTimed)
            val showRightPane = hasUntimed || (editingTask != null && controller.editingFromTimed)
            val useTwoPages = showLeftPane && showRightPane

            Column(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = UNFOLDED_MAX_WIDTH)
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom),
            ) {
                if (homeSearchBar != null) {
                    homeSearchBar()
                }

                if (useTwoPages) {
                    Row(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(if (hingeMargin) 20.dp else 16.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        // Left page: Linear Timeline rail OR opposite-page editor for a right-page jot
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.BottomStart,
                        ) {
                            if (editingTask != null && !controller.editingFromTimed) {
                                JotEditInlinePane(
                                    task = editingTask,
                                    nowMillis = nowMillis,
                                    twentyFourHours = twentyFourHours,
                                    onDismiss = controller::dismissEdit,
                                    onSave = controller::save,
                                    onDelete = controller::delete,
                                    onArchive = controller::archive,
                                    onPreviewAlarm = controller::previewAlarm,
                                )
                            } else if (model.timed.isNotEmpty()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .jotGlass(JotShapes.Panel)
                                        .padding(bottom = 2.dp),
                                ) {
                                    JotTimelineList(
                                        tasks = model.timed,
                                        state = timedListState,
                                        nowMillis = nowMillis,
                                        twentyFourHours = twentyFourHours,
                                        showHeadlineClock = true,
                                        hasTailBelow = model.upcoming.isNotEmpty(),
                                        controller = controller,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (model.upcoming.isNotEmpty()) {
                                        JotTimelineTail(
                                            label = "${model.upcoming.size} after this week",
                                            iconRes = R.drawable.chevron_forward_24px,
                                            showDottedSpine = true,
                                            unfoldedGutter = true,
                                            onClick = { controller.openArchive(JotVaultTab.Upcoming) },
                                        )
                                    }
                                }
                            } else {
                                JotEmptyTimelineHoldCard(
                                    upcomingCount = model.upcoming.size,
                                    onOpenUpcoming = { controller.openArchive(JotVaultTab.Upcoming) },
                                )
                            }
                        }

                        // Right page: Untimed list slab OR opposite-page editor for a left-page timed jot
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.BottomStart,
                        ) {
                            if (editingTask != null && controller.editingFromTimed) {
                                JotEditInlinePane(
                                    task = editingTask,
                                    nowMillis = nowMillis,
                                    twentyFourHours = twentyFourHours,
                                    onDismiss = controller::dismissEdit,
                                    onSave = controller::save,
                                    onDelete = controller::delete,
                                    onArchive = controller::archive,
                                    onPreviewAlarm = controller::previewAlarm,
                                )
                            } else {
                                JotUntimedPane(
                                    model = model,
                                    listState = mainListState,
                                    showDone = showDone,
                                    brief = false,
                                    controller = controller,
                                )
                            }
                        }
                    }
                } else if ((showLeftPane && model.timed.isNotEmpty()) || hasUntimed) {
                    // Single-page centered on the exact same 704dp rail as the capture bar and dock
                    Box(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        if (showLeftPane && model.timed.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .jotGlass(JotShapes.Panel)
                                    .padding(bottom = 2.dp),
                            ) {
                                JotTimelineList(
                                    tasks = model.timed,
                                    state = timedListState,
                                    nowMillis = nowMillis,
                                    twentyFourHours = twentyFourHours,
                                    showHeadlineClock = true,
                                    hasTailBelow = model.upcoming.isNotEmpty(),
                                    controller = controller,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (model.upcoming.isNotEmpty()) {
                                    JotTimelineTail(
                                        label = "${model.upcoming.size} after this week",
                                        iconRes = R.drawable.chevron_forward_24px,
                                        showDottedSpine = true,
                                        unfoldedGutter = true,
                                        onClick = { controller.openArchive(JotVaultTab.Upcoming) },
                                    )
                                }
                            }
                        } else if (hasUntimed) {
                            JotUntimedPane(
                                model = model,
                                listState = mainListState,
                                showDone = showDone,
                                brief = false,
                                controller = controller,
                            )
                        }
                    }
                }

                JotPermissionGate(
                    needsNotifications = model.hasArmedAlarm || model.hasArmedNudge,
                    needsAlarmAccess = model.hasArmedAlarm,
                )

                JotCaptureBar(
                    nowMillis = nowMillis,
                    twentyFourHours = twentyFourHours,
                    onAdd = controller::add,
                    onFocusChanged = { onCaptureFocusChanged?.invoke(it) },
                    inset = false,
                    trailingIdleAction = captureTrailingAction,
                )
            }
        } else {
            // Cover screen: upper untimed glass slab + lower Timeline-and-Capture deck (or pure
            // standalone capture bar on quiet days with zero timed jots).
            val timed = model.timed
            val foldableTimeline = timed.size >= 5
            val timelineExpanded = foldableTimeline && controller.timelineExpanded
            val visibleTimed = if (foldableTimeline && !timelineExpanded) timed.take(3) else timed
            val hasUntimed = model.untimedPinned.isNotEmpty() || model.morning.isNotEmpty() ||
                model.today.isNotEmpty() || model.completed.isNotEmpty()

            // Anchor the whole Cover stack to the bottom right above the dock
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom),
            ) {
                if (homeSearchBar != null) {
                    homeSearchBar()
                }

                if (hasUntimed) {
                    JotUntimedPane(
                        model = model,
                        listState = mainListState,
                        showDone = showDone,
                        brief = timelineExpanded,
                        controller = controller,
                        onCollapseTimeline = { controller.updateTimelineExpanded(false) },
                        modifier = if (timelineExpanded) {
                            Modifier.fillMaxWidth()
                        } else {
                            Modifier
                                .weight(1f, fill = false)
                                .fillMaxWidth()
                        },
                    )
                }

                JotPermissionGate(
                    needsNotifications = model.hasArmedAlarm || model.hasArmedNudge,
                    needsAlarmAccess = model.hasArmedAlarm,
                )

                if (timed.isNotEmpty()) {
                    // Shared glass deck: linear timeline rail directly over the inset capture field
                    Column(
                        modifier = Modifier
                            .then(if (timelineExpanded) Modifier.weight(1f, fill = false) else Modifier)
                            .fillMaxWidth()
                            .jotGlass(JotShapes.Panel)
                            .animateContentSize(animationSpec = tween(220)),
                    ) {
                        if (timelineExpanded) {
                            JotTimelineList(
                                tasks = visibleTimed,
                                state = timedListState,
                                nowMillis = nowMillis,
                                twentyFourHours = twentyFourHours,
                                showHeadlineClock = false,
                                hasTailBelow = false,
                                controller = controller,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        } else {
                            JotTimelineStaticColumn(
                                tasks = visibleTimed,
                                nowMillis = nowMillis,
                                twentyFourHours = twentyFourHours,
                                hasTailBelow = foldableTimeline,
                                controller = controller,
                            )
                        }

                        if (foldableTimeline) {
                            JotTimelineTail(
                                label = if (timelineExpanded) "Show less" else "${timed.size - 3} more this week",
                                iconRes = if (timelineExpanded) {
                                    R.drawable.keyboard_arrow_down_24px
                                } else {
                                    R.drawable.keyboard_arrow_up_24px
                                },
                                showDottedSpine = !timelineExpanded,
                                unfoldedGutter = false,
                                onClick = controller::toggleTimelineExpanded,
                                onVerticalSwipe = { expandUp -> controller.updateTimelineExpanded(expandUp) },
                            )
                        }

                        JotCaptureBar(
                            nowMillis = nowMillis,
                            twentyFourHours = twentyFourHours,
                            onAdd = controller::add,
                            onFocusChanged = { onCaptureFocusChanged?.invoke(it) },
                            inset = true,
                            trailingIdleAction = captureTrailingAction,
                            modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 2.dp, bottom = 6.dp),
                        )
                    }
                } else {
                    // Quiet day: timeline disappears cleanly and only the capture field sits above the dock
                    JotCaptureBar(
                        nowMillis = nowMillis,
                        twentyFourHours = twentyFourHours,
                        onAdd = controller::add,
                        onFocusChanged = { onCaptureFocusChanged?.invoke(it) },
                        inset = false,
                        trailingIdleAction = captureTrailingAction,
                    )
                }
            }
        }
    }

    // Cover screen (or fallback) opens the full Material bottom sheet; Unfolded edits inline on
    // the opposite page so the jot stays visible.
    if (!isUnfolded) {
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
    }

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
            .size(46.dp)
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
                    .padding(top = 10.dp, end = 10.dp)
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
