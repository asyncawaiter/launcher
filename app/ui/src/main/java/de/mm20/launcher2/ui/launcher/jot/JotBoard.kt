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
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layoutId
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

internal val UNFOLDED_MAX_WIDTH = 704.dp

/**
 * The home screen's notes and reminders board (Direction C — Clock First, Refined).
 *
 * - **Cover:** Upper glass slab holds fixed Pinned jots + scrollable Today/Morning/Done rows;
 *   lower glass slab houses the compact linear timeline rail (every alert while there is room; once the screen is full,
 *   the next 3 and any pinned ones with a `"N more this week"` expand rail) paired with the inset `New jot`
 *   capture field. On quiet days with zero timed jots, the timeline disappears cleanly and only
 *   the standalone capture bar sits above the dock.
 * - **Unfolded:** Unified `704dp` width matching the dock, hinge-aware two-page split with a
 *   shared top/bottom alignment: Left page = linear timeline rail with a large clock headline on
 *   the spine, Right page = Pinned/Today/Done slab. Tapping any jot opens the inline dark-glass
 *   editor on the **opposite** page so the jot stays highlighted and visible.
 *
 * @param onScrollAtTopChanged reports whether the lists are at rest (not scrolled), which the
 * launcher needs to tell a swipe down on the board from a swipe down to search.
 * @param onCaptureFocusChanged reports whether the capture bar or the editor is being typed into, so the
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

    // Keep the Unfolded two-page split stable if the user finishes/clears the last timed jot
    // mid-session; reset on ON_STOP so the next quiet visit centers cleanly.
    var holdEmptyTimedPage by remember { mutableStateOf(false) }
    LaunchedEffect(model.timed.isNotEmpty()) {
        if (model.timed.isNotEmpty()) holdEmptyTimedPage = true
    }

    // Auto-collapse the Cover timeline once collapsing it would hide nothing.
    val foldedTimedCount = model.timed.size - model.coverTimed.size
    LaunchedEffect(foldedTimedCount) {
        if (foldedTimedCount == 0 && controller.timelineExpanded) {
            controller.updateTimelineExpanded(false)
        }
    }

    // Back button dismisses inline opposite-page editor on Unfolded.
    BackHandler(enabled = isUnfolded && controller.editDraft != null) {
        controller.dismissEdit()
    }

    val mainListState = rememberLazyListState()
    val timedListState = rememberLazyListState()
    val pinScrollState = rememberScrollState()
    val railScrollState = rememberScrollState()
    val railFolded = remember { mutableStateOf(false) }

    // A reminder that was just added or moved may be on a row the Cover timeline had to fold away.
    val reveal = controller.revealTaskId
    LaunchedEffect(reveal, model, isUnfolded, controller.timelineExpanded) {
        if (reveal == null || isUnfolded || controller.timelineExpanded) return@LaunchedEffect
        if (model.timed.none { it.id == reveal }) return@LaunchedEffect
        // Whether it fits is only known once the new row has been laid out.
        withFrameNanos { }
        withFrameNanos { }
        if (railFolded.value && model.coverTimed.none { it.id == reveal }) {
            controller.updateTimelineExpanded(true)
        } else {
            controller.consumeReveal(reveal)
        }
    }

    val currentOnScrollAtTopChanged by rememberUpdatedState(onScrollAtTopChanged)
    val showsTimedList = isUnfolded || controller.timelineExpanded
    val atRest by remember(showsTimedList) {
        derivedStateOf {
            val timedAtRest = if (showsTimedList) !timedListState.canScrollBackward else !railScrollState.canScrollBackward
            !mainListState.canScrollBackward && !pinScrollState.canScrollBackward && timedAtRest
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
                    controller.resetTimeline()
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

    // Typing anywhere on the board, not just in the capture bar, moves the dock out of the way.
    var captureFocused by remember { mutableStateOf(false) }
    var editorFocused by remember { mutableStateOf(false) }
    val currentOnCaptureFocusChanged by rememberUpdatedState(onCaptureFocusChanged)
    LaunchedEffect(captureFocused || editorFocused) {
        currentOnCaptureFocusChanged?.invoke(captureFocused || editorFocused)
    }
    DisposableEffect(Unit) {
        onDispose { currentOnCaptureFocusChanged?.invoke(false) }
    }

    val editor: @Composable (JotEditDraft) -> Unit = { draft ->
        JotEditInlinePane(
            draft = draft,
            nowMillis = nowMillis,
            twentyFourHours = twentyFourHours,
            onDismiss = controller::dismissEdit,
            onCommit = controller::commitEdit,
            onDelete = controller::delete,
            onArchive = controller::archive,
            onPreviewAlarm = controller::previewAlarm,
            onFocusChanged = { editorFocused = it },
        )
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
            val draft = controller.editDraft
            val hasUntimed = model.untimedPinned.isNotEmpty() || model.morning.isNotEmpty() ||
                model.today.isNotEmpty() || model.completed.isNotEmpty()
            val showLeftPane = model.timed.isNotEmpty() || holdEmptyTimedPage ||
                (draft != null && !controller.editingFromTimed)
            val showRightPane = hasUntimed || (draft != null && controller.editingFromTimed)
            val useTwoPages = showLeftPane && showRightPane

            Column(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = UNFOLDED_MAX_WIDTH)
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom),
            ) {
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
                            if (draft != null && !controller.editingFromTimed) {
                                editor(draft)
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
                            if (draft != null && controller.editingFromTimed) {
                                editor(draft)
                            } else {
                                JotUntimedPane(
                                    model = model,
                                    listState = mainListState,
                                    pinScrollState = pinScrollState,
                                    showDone = showDone,
                                    brief = false,
                                    controller = controller,
                                )
                            }
                        }
                    }
                } else if (draft != null || (showLeftPane && model.timed.isNotEmpty()) || hasUntimed) {
                    // Single-page centered on the exact same 704dp rail as the capture bar and dock
                    Box(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        if (draft != null) {
                            // Opened from the archive or Upcoming with nothing on the facing page.
                            editor(draft)
                        } else if (showLeftPane && model.timed.isNotEmpty()) {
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
                                pinScrollState = pinScrollState,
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
                    onFocusChanged = { captureFocused = it },
                    inset = false,
                    trailingIdleAction = captureTrailingAction,
                )
            }
        } else {
            // Cover screen: upper untimed glass slab + lower Timeline-and-Capture deck (or pure
            // standalone capture bar on quiet days with zero timed jots).
            val timed = model.timed
            val foldableTimeline = foldedTimedCount > 0
            val timelineExpanded = foldableTimeline && controller.timelineExpanded
            val hasUntimed = model.untimedPinned.isNotEmpty() || model.morning.isNotEmpty() ||
                model.today.isNotEmpty() || model.completed.isNotEmpty()

            // Both panels grow with their content until the screen is full. Only then does the
            // timeline fold, and only then does a list scroll. Anchored right above the dock.
            JotSplitColumn(
                modifier = Modifier
                    .weight(1f)
                    .wrapContentHeight(Alignment.Bottom)
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 8.dp),
                spacing = 8.dp,
            ) {
                if (hasUntimed) {
                    JotUntimedPane(
                        model = model,
                        listState = mainListState,
                        pinScrollState = pinScrollState,
                        showDone = showDone,
                        brief = timelineExpanded,
                        controller = controller,
                        onCollapseTimeline = { controller.updateTimelineExpanded(false) },
                        modifier = Modifier.layoutId(if (timelineExpanded) JotSplit.Rest else JotSplit.First),
                    )
                }

                JotPermissionGate(
                    needsNotifications = model.hasArmedAlarm || model.hasArmedNudge,
                    needsAlarmAccess = model.hasArmedAlarm,
                )

                if (timed.isNotEmpty()) {
                    // Shared glass deck: linear timeline rail directly over the inset capture field
                    JotSplitColumn(
                        modifier = Modifier
                            .layoutId(if (timelineExpanded) JotSplit.First else JotSplit.Rest)
                            .fillMaxWidth()
                            .jotGlass(JotShapes.Panel)
                            .animateContentSize(animationSpec = tween(220)),
                    ) {
                        val timelineTail = @Composable { hiddenCount: Int ->
                            JotTimelineTail(
                                label = if (timelineExpanded) "Show less" else "$hiddenCount more this week",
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
                        if (timelineExpanded) {
                            JotTimelineList(
                                tasks = timed,
                                state = timedListState,
                                nowMillis = nowMillis,
                                twentyFourHours = twentyFourHours,
                                showHeadlineClock = false,
                                hasTailBelow = false,
                                controller = controller,
                                modifier = Modifier.layoutId(JotSplit.First),
                            )
                            timelineTail(0)
                        } else {
                            // A row in use stays, even if opening it is what uses up the room.
                            val keep = model.coverTimed.mapTo(HashSet()) { it.id }
                            controller.expandedTaskId?.let(keep::add)
                            controller.swipedTaskId?.let(keep::add)
                            JotTimelineRail(
                                tasks = timed,
                                keep = keep,
                                folded = railFolded,
                                scrollState = railScrollState,
                                modifier = Modifier.layoutId(JotSplit.Rest),
                                tail = timelineTail,
                            ) { index, task ->
                                JotTimelineCoverRow(
                                    task = task,
                                    isFirst = index == 0,
                                    isLast = index == timed.lastIndex,
                                    nowMillis = nowMillis,
                                    twentyFourHours = twentyFourHours,
                                    controller = controller,
                                )
                            }
                        }

                        JotCaptureBar(
                            nowMillis = nowMillis,
                            twentyFourHours = twentyFourHours,
                            onAdd = controller::add,
                            onFocusChanged = { captureFocused = it },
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
                        onFocusChanged = { captureFocused = it },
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
            draft = controller.editDraft,
            nowMillis = nowMillis,
            twentyFourHours = twentyFourHours,
            onDismiss = controller::dismissEdit,
            onCommit = controller::commitEdit,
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
        onEditArchived = controller::editFromVault,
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

    controller.scheduleRequest?.let { request ->
        JotScheduleDialog(
            initial = request.schedule,
            initialAlarm = request.alarm,
            promptText = request.promptText,
            twentyFourHours = twentyFourHours,
            onDismiss = controller::dismissSchedule,
            onConfirm = controller::confirmSchedule,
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
            .size(38.dp)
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
            modifier = Modifier.size(19.dp),
        )
        if (totalCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 7.dp, end = 7.dp)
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
