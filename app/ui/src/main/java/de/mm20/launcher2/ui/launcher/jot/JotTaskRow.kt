package de.mm20.launcher2.ui.launcher.jot

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.ui.R
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val TYPE_SECTION = 0
private const val TYPE_ACTIVE = 1
private const val TYPE_DONE_HEADER = 2
private const val TYPE_COMPLETED = 3

private val SWIPE_ACTION_WIDTH = 72.dp
private val SWIPE_REVEAL_WIDTH = SWIPE_ACTION_WIDTH * 2
private val SWIPE_PIN_THRESHOLD = 72.dp
private val SWIPE_MAX_RIGHT = 112.dp
private val SWIPE_MAX_LEFT = 164.dp
private val SWIPE_REVEAL_SNAP_THRESHOLD = 56.dp

/**
 * A section list anchored to its bottom edge: few jots sit right above the capture bar, more
 * jots grow upwards, and only then does the list start to scroll.
 *
 * @param rows ordered bottom to top, see [JotBoardModel.rows].
 * @param nowMillis the current time, quantized to the minute.
 */
@Composable
internal fun JotTaskList(
    rows: List<JotRow>,
    state: LazyListState,
    nowMillis: Long,
    twentyFourHours: Boolean,
    controller: JotBoardController,
    modifier: Modifier = Modifier,
) {
    val reveal = controller.revealTaskId
    LaunchedEffect(reveal, rows) {
        if (reveal == null) return@LaunchedEffect
        val index = rows.indexOfFirst { it.key == reveal }
        if (index < 0) return@LaunchedEffect
        // Let the new row be measured first, then only scroll if it ended up off screen.
        withFrameNanos { }
        if (state.layoutInfo.visibleItemsInfo.none { it.key == reveal }) {
            state.animateScrollToItem(index)
        }
        controller.consumeReveal(reveal)
    }

    LazyColumn(
        state = state,
        modifier = modifier.fadeScrollEdges(state),
        reverseLayout = true,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.Bottom),
        contentPadding = PaddingValues(top = 12.dp, bottom = 10.dp),
    ) {
        items(
            items = rows,
            key = { it.key },
            contentType = {
                when (it) {
                    is JotRow.Section -> TYPE_SECTION
                    is JotRow.Active -> TYPE_ACTIVE
                    is JotRow.DoneHeader -> TYPE_DONE_HEADER
                    is JotRow.Completed -> TYPE_COMPLETED
                }
            },
        ) { row ->
            when (row) {
                is JotRow.Section -> JotSectionLabel(
                    title = row.title,
                    modifier = Modifier.animateRow(this),
                )

                is JotRow.Active -> JotTaskRow(
                    task = row.task,
                    shape = JotShapes.grouped(row.first, row.last),
                    // Untimed rows never need the clock, so they skip the once-a-minute update.
                    nowMillis = if (row.task.dueAt != null) nowMillis else 0L,
                    twentyFourHours = twentyFourHours,
                    expanded = controller.expandedTaskId == row.task.id,
                    swipedOpen = controller.swipedTaskId == row.task.id,
                    completing = row.task.id in controller.completingIds,
                    controller = controller,
                    modifier = Modifier.animateRow(this),
                )

                is JotRow.DoneHeader -> JotDoneHeader(
                    count = row.count,
                    expanded = row.expanded,
                    controller = controller,
                    modifier = Modifier.animateRow(this),
                )

                is JotRow.Completed -> JotCompletedRow(
                    task = row.task,
                    shape = JotShapes.grouped(row.first, row.last),
                    controller = controller,
                    modifier = Modifier.animateRow(this),
                )
            }
        }
    }
}

private fun Modifier.animateRow(scope: LazyItemScope): Modifier = with(scope) {
    animateItem(fadeInSpec = tween(140), fadeOutSpec = tween(110))
}

/**
 * Rows scrolling past the top edge (towards the search bar) or past the bottom edge (towards the
 * capture bar) dissolve smoothly instead of being hard-clipped mid-row.
 */
private fun Modifier.fadeScrollEdges(state: LazyListState): Modifier = this
    .graphicsLayer {
        compositingStrategy = if (state.canScrollForward || state.canScrollBackward) {
            CompositingStrategy.Offscreen
        } else {
            CompositingStrategy.Auto
        }
    }
    .drawWithCache {
        val fade = 22.dp.toPx()
        val topBrush = Brush.verticalGradient(
            colors = listOf(Color.Transparent, Color.Black),
            startY = 0f,
            endY = fade,
        )
        val bottomBrush = Brush.verticalGradient(
            colors = listOf(Color.Black, Color.Transparent),
            startY = (size.height - fade).coerceAtLeast(0f),
            endY = size.height,
        )
        onDrawWithContent {
            drawContent()
            if (state.canScrollForward) {
                drawRect(
                    brush = topBrush,
                    size = Size(size.width, fade),
                    blendMode = BlendMode.DstIn,
                )
            }
            if (state.canScrollBackward) {
                val top = (size.height - fade).coerceAtLeast(0f)
                drawRect(
                    brush = bottomBrush,
                    topLeft = Offset(0f, top),
                    size = Size(size.width, size.height - top),
                    blendMode = BlendMode.DstIn,
                )
            }
        }
    }

@Composable
private fun JotSectionLabel(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, top = 16.dp, bottom = 6.dp),
        color = JotColors.Ink.copy(alpha = 0.86f),
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.2.sp,
        maxLines = 1,
        softWrap = false,
        style = LocalTextStyle.current.copy(shadow = JotWallpaperShadow),
    )
}

@Composable
private fun JotTaskRow(
    task: JotTask,
    shape: Shape,
    nowMillis: Long,
    twentyFourHours: Boolean,
    expanded: Boolean,
    swipedOpen: Boolean,
    completing: Boolean,
    controller: JotBoardController,
    modifier: Modifier = Modifier,
) {
    val dueAt = task.dueAt
    val armed = task.hasActiveTrigger
    val overdue = dueAt != null && dueAt < nowMillis - 60_000L
    val tint = when {
        overdue -> JotColors.Alarm
        armed -> task.alertTier.tint()
        else -> JotColors.InkMuted
    }

    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val revealWidthPx = with(density) { SWIPE_REVEAL_WIDTH.toPx() }
    val pinThresholdPx = with(density) { SWIPE_PIN_THRESHOLD.toPx() }
    val maxRightPx = with(density) { SWIPE_MAX_RIGHT.toPx() }
    val maxLeftPx = with(density) { SWIPE_MAX_LEFT.toPx() }
    val revealSnapPx = with(density) { SWIPE_REVEAL_SNAP_THRESHOLD.toPx() }

    val offsetX = remember(task.id) { Animatable(0f) }
    val currentTask by rememberUpdatedState(task)
    val currentExpanded by rememberUpdatedState(expanded)
    val currentSwipedOpen by rememberUpdatedState(swipedOpen)

    LaunchedEffect(swipedOpen) {
        if (!swipedOpen && offsetX.value != 0f) {
            offsetX.animateTo(
                targetValue = 0f,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            )
        }
    }

    LaunchedEffect(expanded) {
        if (expanded && offsetX.value != 0f) {
            offsetX.animateTo(
                targetValue = 0f,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape),
    ) {
        val currentOffset = offsetX.value

        // Left-to-right swipe backdrop: Pin / Unpin
        if (currentOffset > 0.5f) {
            val pastThreshold = currentOffset >= pinThresholdPx
            Row(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        JotColors.Nudge.copy(alpha = if (pastThreshold) 0.34f else 0.18f)
                    )
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.keep_24px),
                    contentDescription = null,
                    tint = JotColors.Nudge,
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer {
                            val s = if (pastThreshold) 1.15f else 1f
                            scaleX = s
                            scaleY = s
                        },
                )
                Text(
                    text = if (task.pinned) "Unpin" else "Pin to top",
                    color = JotColors.Nudge,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }

        // Right-to-left swipe backdrop: Archive + Delete side by side
        if (currentOffset < -0.5f) {
            Row(
                modifier = Modifier
                    .matchParentSize()
                    .background(Color(0xFF0E121A)),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier
                        .width(SWIPE_ACTION_WIDTH)
                        .fillMaxHeight()
                        .background(JotColors.Archive.copy(alpha = 0.24f))
                        .clickable(
                            role = Role.Button,
                            onClickLabel = "Archive jot",
                        ) {
                            scope.launch {
                                offsetX.animateTo(0f, tween(110))
                                controller.archive(currentTask)
                            }
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.archive_24px),
                        contentDescription = null,
                        tint = JotColors.Archive,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "Archive",
                        color = JotColors.Archive,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                Column(
                    modifier = Modifier
                        .width(SWIPE_ACTION_WIDTH)
                        .fillMaxHeight()
                        .background(JotColors.Alarm.copy(alpha = 0.26f))
                        .clickable(
                            role = Role.Button,
                            onClickLabel = "Delete jot",
                        ) {
                            scope.launch {
                                offsetX.animateTo(0f, tween(110))
                                controller.delete(currentTask)
                            }
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.delete_24px),
                        contentDescription = null,
                        tint = JotColors.Alarm,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "Delete",
                        color = JotColors.Alarm,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }

        // Foreground card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .jotGlass(shape)
                .pointerInput(task.id) {
                    var crossedPinDetent = false
                    detectHorizontalDragGestures(
                        onDragStart = {
                            crossedPinDetent = false
                            if (controller.swipedTaskId != null && controller.swipedTaskId != currentTask.id) {
                                controller.closeSwipe()
                            }
                            if (currentExpanded) {
                                controller.toggleQuickSchedule(currentTask)
                            }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            scope.launch {
                                val current = offsetX.value
                                val scaledDelta = if (current > pinThresholdPx && dragAmount > 0f) {
                                    dragAmount * 0.35f
                                } else if (current < -revealWidthPx && dragAmount < 0f) {
                                    dragAmount * 0.35f
                                } else {
                                    dragAmount
                                }
                                val next = (current + scaledDelta).coerceIn(-maxLeftPx, maxRightPx)
                                offsetX.snapTo(next)
                                val nowCrossed = next >= pinThresholdPx
                                if (nowCrossed && !crossedPinDetent) {
                                    crossedPinDetent = true
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                } else if (!nowCrossed && crossedPinDetent) {
                                    crossedPinDetent = false
                                }
                            }
                        },
                        onDragEnd = {
                            scope.launch {
                                val finalOffset = offsetX.value
                                when {
                                    finalOffset >= pinThresholdPx -> {
                                        controller.togglePin(currentTask)
                                        offsetX.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                        )
                                    }

                                    finalOffset <= -revealSnapPx -> {
                                        controller.openSwipe(currentTask.id)
                                        offsetX.animateTo(
                                            targetValue = -revealWidthPx,
                                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                        )
                                    }

                                    else -> {
                                        if (currentSwipedOpen) controller.closeSwipe()
                                        offsetX.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                        )
                                    }
                                }
                            }
                        },
                        onDragCancel = {
                            scope.launch {
                                val target = if (currentSwipedOpen) -revealWidthPx else 0f
                                offsetX.animateTo(
                                    targetValue = target,
                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                )
                            }
                        },
                    )
                },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable(
                        onClickLabel = if (swipedOpen) "Close actions" else "Edit",
                        onClick = {
                            if (swipedOpen) {
                                controller.closeSwipe()
                            } else {
                                controller.edit(task)
                            }
                        },
                    )
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(
                            role = Role.Checkbox,
                            onClickLabel = "Mark done",
                            onClick = { controller.complete(task) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(
                            if (completing) R.drawable.check_circle_24px_filled else R.drawable.circle_24px
                        ),
                        contentDescription = null,
                        tint = when {
                            completing -> JotColors.Done
                            armed || overdue -> tint
                            else -> JotColors.Ink.copy(alpha = 0.55f)
                        },
                        modifier = Modifier.size(24.dp),
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 4.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = task.text,
                        color = if (completing) JotColors.InkFaint else JotColors.Ink,
                        fontSize = 16.sp,
                        lineHeight = 21.sp,
                        fontWeight = FontWeight.Medium,
                        textDecoration = if (completing) TextDecoration.LineThrough else null,
                    )
                    if (dueAt != null) {
                        val localSummary = remember(dueAt, nowMillis, twentyFourHours) {
                            JotTimeParser.formatLocalDueSummary(
                                targetMillis = dueAt,
                                nowMillis = nowMillis,
                                twentyFourHours = twentyFourHours,
                            )
                        }
                        val worldTag = remember(
                            dueAt,
                            twentyFourHours,
                            task.sourceCity,
                            task.sourceZoneId,
                        ) {
                            JotWorldClockBridge.formatSourceZoneTag(
                                dueAt = dueAt,
                                sourceCity = task.sourceCity,
                                sourceZoneId = task.sourceZoneId,
                                twentyFourHours = twentyFourHours,
                            )
                        }
                        JotDueLines(
                            localSummary = localSummary,
                            worldTag = worldTag,
                            primaryColor = tint,
                            secondaryColor = tint.copy(alpha = 0.78f),
                        )
                    }
                }

                if (task.pinned) {
                    Icon(
                        painter = painterResource(R.drawable.keep_24px),
                        contentDescription = "Pinned",
                        tint = JotColors.Nudge.copy(alpha = 0.88f),
                        modifier = Modifier.size(16.dp),
                    )
                }

                JotIconButton(
                    icon = if (armed) task.alertTier.icon() else R.drawable.notifications_24px,
                    contentDescription = if (dueAt == null) "Add reminder" else "Change reminder",
                    tint = when {
                        expanded -> JotColors.Ink
                        armed || overdue -> tint
                        else -> JotColors.InkFaint
                    },
                    onClick = { controller.toggleQuickSchedule(task) },
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(tween(160)) + fadeIn(tween(120)),
                exit = shrinkVertically(tween(130)) + fadeOut(tween(90)),
            ) {
                JotQuickScheduleStrip(task = task, controller = controller)
            }
        }
    }
}

/**
 * Fixed 2-row schedule grid (zero horizontal scrolling). One tap on a preset schedules the jot.
 * The alarm switch applies at once to a jot that already has a time, and otherwise to whichever
 * preset is tapped next.
 */
@Composable
private fun JotQuickScheduleStrip(task: JotTask, controller: JotBoardController) {
    val context = LocalContext.current
    val worldClockAvailable = remember(context) {
        JotWorldClockBridge.isZoneboardPickerAvailable(context)
    }
    var alarm by remember(task.id, task.alertTier) {
        mutableStateOf(task.alertTier == JotAlertTier.Alarm)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            JotChip(
                label = "Alarm",
                icon = R.drawable.alarm_24px,
                selected = alarm,
                accent = JotColors.Alarm,
                onClick = {
                    val next = !alarm
                    alarm = next
                    controller.setAlarm(task, next)
                },
            )
            if (task.dueAt != null) {
                Spacer(Modifier.weight(1f))
                JotChip(
                    label = "Clear",
                    icon = R.drawable.close_20px,
                    onClick = { controller.clearSchedule(task) },
                )
            }
        }
        JotQuickTimeGrid(
            worldClockAvailable = worldClockAvailable,
            onSelectPreset = { preset -> controller.schedule(task, preset, alarm) },
            onPickTime = { controller.requestTimePick(task, alarm) },
            onPickWorldTime = { controller.requestWorldTimePick(task, alarm) },
        )
    }
}

@Composable
private fun JotDoneHeader(
    count: Int,
    expanded: Boolean,
    controller: JotBoardController,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable(
                    role = Role.Button,
                    onClickLabel = if (expanded) "Hide done" else "Show done",
                    onClick = controller::toggleShowDone,
                )
                .padding(start = 14.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val labelStyle = LocalTextStyle.current.copy(shadow = JotWallpaperShadow)
            Text(
                text = "Done",
                color = JotColors.Ink.copy(alpha = 0.86f),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.2.sp,
                maxLines = 1,
                softWrap = false,
                style = labelStyle,
            )
            Text(
                text = count.toString(),
                color = JotColors.InkMuted,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
                style = labelStyle,
            )
            Icon(
                painter = painterResource(
                    if (expanded) R.drawable.keyboard_arrow_up_24px else R.drawable.keyboard_arrow_down_24px
                ),
                contentDescription = null,
                tint = JotColors.InkMuted,
                modifier = Modifier.size(20.dp),
            )
        }
        Box(Modifier.weight(1f))
        if (expanded) {
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(role = Role.Button, onClick = controller::clearDone)
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Clear",
                    color = JotColors.Ink.copy(alpha = 0.86f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    style = LocalTextStyle.current.copy(shadow = JotWallpaperShadow),
                )
            }
        }
    }
}

@Composable
private fun JotCompletedRow(
    task: JotTask,
    shape: Shape,
    controller: JotBoardController,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .jotGlass(shape, color = JotColors.GlassDim)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        JotIconButton(
            icon = R.drawable.check_circle_24px_filled,
            contentDescription = "Mark not done",
            tint = JotColors.Done.copy(alpha = 0.80f),
            onClick = { controller.restore(task) },
        )
        Text(
            text = task.text,
            color = JotColors.InkMuted,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            textDecoration = TextDecoration.LineThrough,
            modifier = Modifier
                .weight(1f)
                .padding(start = 4.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        )
        JotIconButton(
            icon = R.drawable.delete_24px,
            contentDescription = "Delete",
            tint = JotColors.InkFaint,
            onClick = { controller.delete(task) },
        )
    }
}
