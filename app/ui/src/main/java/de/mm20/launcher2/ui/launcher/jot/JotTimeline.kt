package de.mm20.launcher2.ui.launcher.jot

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.ui.R

private val COVER_GUTTER_WIDTH = 82.dp
private val UNFOLDED_GUTTER_WIDTH = 96.dp
private val NODE_COL_WIDTH = 38.dp
private val NODE_RADIUS = 10.dp

/**
 * Shared vertical linear timeline used on both Cover (anchored right above the inset New jot field)
 * and Unfolded (left glass page, with the next alert promoted to a large clock headline right on
 * the rail).
 *
 * Every timed label, countdown, and world clock pill wraps cleanly via [FlowRow] — never ellipsized.
 */
@Composable
internal fun JotTimelineList(
    tasks: List<JotTask>,
    state: LazyListState,
    nowMillis: Long,
    twentyFourHours: Boolean,
    showHeadlineClock: Boolean,
    hasTailBelow: Boolean,
    controller: JotBoardController,
    modifier: Modifier = Modifier,
) {
    val reveal = controller.revealTaskId
    LaunchedEffect(reveal, tasks) {
        if (reveal == null) return@LaunchedEffect
        val index = tasks.indexOfFirst { it.id == reveal }
        if (index < 0) return@LaunchedEffect
        withFrameNanos { }
        if (state.layoutInfo.visibleItemsInfo.none { it.key == reveal }) {
            state.animateScrollToItem(index)
        }
        controller.consumeReveal(reveal)
    }

    val gutterWidth = if (showHeadlineClock) UNFOLDED_GUTTER_WIDTH else COVER_GUTTER_WIDTH

    LazyColumn(
        state = state,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(top = 2.dp, bottom = 2.dp),
    ) {
        itemsIndexed(
            items = tasks,
            key = { _, task -> task.id },
        ) { index, task ->
            val isNext = index == 0
            val isLast = index == tasks.lastIndex
            JotTimelineRow(
                task = task,
                isFirst = isNext,
                isLast = isLast,
                showHeadlineClock = showHeadlineClock && isNext,
                hasTailBelow = hasTailBelow,
                gutterWidth = gutterWidth,
                nowMillis = nowMillis,
                twentyFourHours = twentyFourHours,
                expanded = controller.expandedTaskId == task.id,
                swipedOpen = controller.swipedTaskId == task.id,
                editing = controller.editDraft?.id == task.id,
                completing = task.id in controller.completingIds,
                controller = controller,
                modifier = Modifier.animateItem(
                    fadeInSpec = tween(140),
                    fadeOutSpec = tween(110),
                ),
            )
        }
    }
}

/**
 * Non-scrolling compact timeline column for Cover at rest (shows up to 3–4 rows cleanly sized to
 * their exact height without nested scroll overhead).
 */
@Composable
internal fun JotTimelineStaticColumn(
    tasks: List<JotTask>,
    nowMillis: Long,
    twentyFourHours: Boolean,
    hasTailBelow: Boolean,
    controller: JotBoardController,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
    ) {
        tasks.forEachIndexed { index, task ->
            val isNext = index == 0
            val isLast = index == tasks.lastIndex
            JotTimelineRow(
                task = task,
                isFirst = isNext,
                isLast = isLast,
                showHeadlineClock = false,
                hasTailBelow = hasTailBelow,
                gutterWidth = COVER_GUTTER_WIDTH,
                nowMillis = nowMillis,
                twentyFourHours = twentyFourHours,
                expanded = controller.expandedTaskId == task.id,
                swipedOpen = controller.swipedTaskId == task.id,
                editing = controller.editDraft?.id == task.id,
                completing = task.id in controller.completingIds,
                controller = controller,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun JotTimelineRow(
    task: JotTask,
    isFirst: Boolean,
    isLast: Boolean,
    showHeadlineClock: Boolean,
    hasTailBelow: Boolean,
    gutterWidth: Dp,
    nowMillis: Long,
    twentyFourHours: Boolean,
    expanded: Boolean,
    swipedOpen: Boolean,
    editing: Boolean,
    completing: Boolean,
    controller: JotBoardController,
    modifier: Modifier = Modifier,
) {
    val schedule = task.schedule ?: return
    val dueAt = schedule.dueAt
    val isAlarm = task.alertTier == JotAlertTier.Alarm
    val overdue = task.isOverdue(nowMillis - 60_000L)
    val tierTint = when {
        overdue || isAlarm -> JotColors.Alarm
        else -> JotColors.Nudge
    }
    val bandColor = when {
        overdue || isAlarm -> JotColors.AlarmBand
        else -> JotColors.NudgeBand
    }

    val (dayLabel, clockLabel) = remember(dueAt, nowMillis, twentyFourHours) {
        JotTimeParser.formatTimelineParts(
            targetMillis = dueAt,
            nowMillis = nowMillis,
            twentyFourHours = twentyFourHours,
        ).let { if (schedule.allDay) it.copy(second = "All day") else it }
    }
    val headlineTime = remember(schedule, nowMillis, twentyFourHours) {
        if (schedule.allDay) {
            JotTimeParser.formatDay(dueAt, nowMillis)
        } else {
            JotTimeParser.formatShortTime(dueAt, nowMillis, twentyFourHours = twentyFourHours)
        }
    }
    val relativeLabel = remember(schedule, nowMillis) { JotScheduleLabels.relative(schedule, nowMillis) }
    // What the gutter does not say. None of these exist on a plain reminder.
    val facts = remember(task, nowMillis, twentyFourHours) {
        buildList {
            if (schedule.allDay && showHeadlineClock) add(R.drawable.today_24px to "All day")
            if (schedule.endAt != null) {
                add(R.drawable.schedule_24px to "to " + JotScheduleLabels.endLabel(schedule, nowMillis, twentyFourHours))
            }
            schedule.repeat?.let { add(R.drawable.autorenew_24px to JotScheduleLabels.repeat(it)) }
            if (schedule.remindBeforeMinutes > 0) {
                add(R.drawable.notifications_24px to JotScheduleLabels.lead(schedule.remindBeforeMinutes, schedule.allDay))
            }
            task.snoozedUntil?.takeIf { it > nowMillis }?.let {
                add(R.drawable.snooze_24px to JotTimeParser.formatShortTime(it, nowMillis, twentyFourHours = twentyFourHours))
            }
            if (task.pinned) add(R.drawable.keep_24px to "Pinned")
        }
    }
    val hasMarks = task.note != null || task.checklist.isNotEmpty()
    val worldTag = remember(dueAt, twentyFourHours, task.sourceCity, task.sourceZoneId) {
        JotWorldClockBridge.formatSourceZoneTag(
            dueAt = dueAt,
            sourceCity = task.sourceCity,
            sourceZoneId = task.sourceZoneId,
            twentyFourHours = twentyFourHours,
        )
    }

    val rowBackground = when {
        editing -> Modifier.background(JotColors.EditingHighlight)
        expanded -> Modifier.background(JotColors.ActiveRowHighlight)
        isFirst -> Modifier.background(
            Brush.horizontalGradient(
                0f to bandColor,
                0.92f to Color.Transparent,
            )
        )
        else -> Modifier
    }

    JotSwipeRow(
        task = task,
        expanded = expanded,
        swipedOpen = swipedOpen,
        controller = controller,
        modifier = modifier.then(rowBackground),
    ) { swipeLeftActive ->
        // When the Archive/Delete tray slides over the trailing edge, collapse the left time
        // gutter so the jot title stays readable and never gets pushed off screen.
        val activeGutter = if (swipeLeftActive) 6.dp else gutterWidth
        val headlineHeight = if (showHeadlineClock) 50.dp else 0.dp
        val nodeCenterY = headlineHeight + (if (isFirst && !showHeadlineClock) 3.dp else 0.dp) + 22.dp

        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        if (swipeLeftActive) return@drawBehind
                        val x = activeGutter.toPx() + (NODE_COL_WIDTH.toPx() / 2f)
                        val cy = nodeCenterY.toPx()
                        val r = NODE_RADIUS.toPx()
                        val gap = 4.dp.toPx()
                        val strokeW = 1.5.dp.toPx()

                        if (!isFirst) {
                            val topEnd = (cy - r - gap).coerceAtLeast(0f)
                            if (topEnd > 0f) {
                                drawLine(
                                    color = JotColors.RailLine,
                                    start = Offset(x, 0f),
                                    end = Offset(x, topEnd),
                                    strokeWidth = strokeW,
                                )
                            }
                        }

                        if (!expanded) {
                            val bottomStart = cy + r + gap
                            if (bottomStart < size.height) {
                                if (isLast && !hasTailBelow) {
                                    drawLine(
                                        brush = Brush.verticalGradient(
                                            colors = listOf(JotColors.RailLine, Color.Transparent),
                                            startY = bottomStart,
                                            endY = size.height,
                                        ),
                                        start = Offset(x, bottomStart),
                                        end = Offset(x, size.height),
                                        strokeWidth = strokeW,
                                    )
                                } else {
                                    drawLine(
                                        color = JotColors.RailLine,
                                        start = Offset(x, bottomStart),
                                        end = Offset(x, size.height),
                                        strokeWidth = strokeW,
                                    )
                                }
                            }
                        }
                    },
            ) {
            // Unfolded headline clock seated directly above the rail node
            if (showHeadlineClock && !swipeLeftActive) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .clickable(
                            role = Role.Button,
                            onClickLabel = "Change reminder time",
                            onClick = { controller.toggleQuickSchedule(task) },
                        )
                        .padding(start = 18.dp, end = 16.dp, top = 12.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = headlineTime,
                        color = tierTint,
                        fontSize = 29.sp,
                        lineHeight = 34.sp,
                        fontWeight = FontWeight.Light,
                        letterSpacing = (-0.5).sp,
                        maxLines = 1,
                        softWrap = false,
                    )
                    JotCountdownPill(
                        label = relativeLabel,
                        fillColor = tierTint,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .padding(
                        top = if (isFirst && !showHeadlineClock) 3.dp else 0.dp,
                        bottom = if (isFirst) 3.dp else 0.dp,
                        end = if (swipeLeftActive) 118.dp else 10.dp,
                    ),
                verticalAlignment = Alignment.Top,
            ) {
                // Left time / tier gutter
                if (!swipeLeftActive) {
                    Column(
                        modifier = Modifier
                            .width(activeGutter)
                            .clickable(
                                role = Role.Button,
                                onClickLabel = "Change reminder time",
                                onClick = { controller.toggleQuickSchedule(task) },
                            )
                            .padding(
                                top = if (showHeadlineClock) 10.dp else 9.dp,
                                bottom = 8.dp,
                                start = 6.dp,
                                end = 2.dp,
                            ),
                        horizontalAlignment = Alignment.End,
                    ) {
                        if (showHeadlineClock) {
                            JotTierBadge(isAlarm = isAlarm || overdue)
                        } else {
                            Text(
                                text = dayLabel,
                                color = if (isFirst) JotColors.Ink else JotColors.InkMuted,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                fontWeight = if (isFirst) FontWeight.SemiBold else FontWeight.Medium,
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                softWrap = false,
                            )
                            Text(
                                text = clockLabel,
                                color = tierTint,
                                fontSize = if (isFirst) 14.5.sp else 13.sp,
                                lineHeight = 18.sp,
                                fontWeight = if (isFirst) FontWeight.Bold else FontWeight.SemiBold,
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                } else {
                    Box(Modifier.width(6.dp))
                }

                // Rail node checkbox
                Box(
                    modifier = Modifier
                        .width(NODE_COL_WIDTH)
                        .padding(top = 3.dp)
                        .heightIn(min = 38.dp)
                        .clip(CircleShape)
                        .clickable(
                            role = Role.Checkbox,
                            onClickLabel = "Mark done",
                            onClick = { controller.complete(task) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    JotTimelineNode(
                        isAlarm = isAlarm || overdue,
                        isNext = isFirst,
                        completing = completing,
                        tint = tierTint,
                    )
                }

                // Title + metadata FlowRow (zero truncation)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 2.dp, bottom = 7.dp),
                ) {
                    Text(
                        text = task.text,
                        color = if (completing) JotColors.InkFaint else JotColors.Ink,
                        fontSize = when {
                            showHeadlineClock -> 16.sp
                            else -> 14.5.sp
                        },
                        lineHeight = if (showHeadlineClock) 21.sp else 19.sp,
                        fontWeight = if (isFirst) FontWeight.SemiBold else FontWeight.Medium,
                        textDecoration = if (completing) TextDecoration.LineThrough else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .jotSwipeSemantics(task, controller)
                            .clickable(
                                onClickLabel = if (swipedOpen) "Close actions" else "Edit",
                                onClick = {
                                    if (swipedOpen) {
                                        controller.closeSwipe()
                                    } else {
                                        controller.edit(task, fromTimed = true)
                                    }
                                },
                            )
                            .padding(top = 9.dp, bottom = 3.dp, end = 4.dp),
                    )

                    val showMeta = !showHeadlineClock || worldTag != null || facts.isNotEmpty() || hasMarks
                    if (showMeta && !swipeLeftActive) {
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = "Change reminder",
                                    onClick = { controller.toggleQuickSchedule(task) },
                                )
                                .padding(top = 1.dp, bottom = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (!showHeadlineClock) {
                                JotTierBadge(isAlarm = isAlarm || overdue)
                                if (isFirst) {
                                    JotCountdownPill(
                                        label = relativeLabel,
                                        fillColor = tierTint,
                                    )
                                } else {
                                    Text(
                                        text = relativeLabel,
                                        color = if (overdue) JotColors.Alarm else JotColors.InkMuted,
                                        fontSize = 12.sp,
                                        lineHeight = 18.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.align(Alignment.CenterVertically),
                                    )
                                }
                            }
                            if (worldTag != null) {
                                JotWorldPill(label = worldTag)
                            }
                            JotDetailMarks(task, Modifier.align(Alignment.CenterVertically))
                            facts.forEach { (icon, label) ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    modifier = Modifier.align(Alignment.CenterVertically),
                                ) {
                                    Icon(
                                        painter = painterResource(icon),
                                        contentDescription = null,
                                        tint = JotColors.InkMuted,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Text(
                                        text = label,
                                        color = JotColors.InkMuted,
                                        fontSize = 11.5.sp,
                                        lineHeight = 16.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                        }
                    }
                }
            }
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
 * Alarm = double coral ring (2.4dp ring + 3.5dp soft halo).
 * Nudge = single amber ring (1.8dp stroke, subtle fill when next-up).
 * Completing = filled green check circle.
 */
@Composable
private fun JotTimelineNode(
    isAlarm: Boolean,
    isNext: Boolean,
    completing: Boolean,
    tint: Color,
) {
    Box(
        modifier = Modifier.size(28.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (completing) {
            Icon(
                painter = painterResource(R.drawable.check_circle_24px_filled),
                contentDescription = null,
                tint = JotColors.Done,
                modifier = Modifier.size(22.dp),
            )
        } else {
            Canvas(modifier = Modifier.size(28.dp)) {
                val r = NODE_RADIUS.toPx()
                if (isAlarm) {
                    drawCircle(
                        color = JotColors.AlarmHalo,
                        radius = r + 3.2.dp.toPx(),
                    )
                    if (isNext) {
                        drawCircle(
                            color = JotColors.AlarmHalo,
                            radius = r,
                        )
                    }
                    drawCircle(
                        color = tint,
                        radius = r,
                        style = Stroke(width = 2.4.dp.toPx()),
                    )
                } else {
                    if (isNext) {
                        drawCircle(
                            color = JotColors.NudgeHalo,
                            radius = r,
                        )
                    }
                    drawCircle(
                        color = tint,
                        radius = r,
                        style = Stroke(width = 1.8.dp.toPx()),
                    )
                }
            }
        }
    }
}

@Composable
internal fun JotTierBadge(
    isAlarm: Boolean,
    modifier: Modifier = Modifier,
) {
    if (isAlarm) {
        Row(
            modifier = modifier
                .clip(RoundedCornerShape(10.dp))
                .background(JotColors.AlarmBadgeBg)
                .padding(start = 5.dp, end = 7.dp, top = 1.dp, bottom = 1.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.alarm_24px),
                contentDescription = null,
                tint = JotColors.AlarmBadgeText,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = "Alarm",
                color = JotColors.AlarmBadgeText,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
            )
        }
    } else {
        Row(
            modifier = modifier.padding(vertical = 1.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.notifications_24px),
                contentDescription = null,
                tint = JotColors.Nudge,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = "Nudge",
                color = JotColors.Nudge,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
internal fun JotCountdownPill(
    label: String,
    fillColor: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(fillColor)
            .padding(horizontal = 8.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = JotColors.CountdownOnPill,
            fontSize = 11.5.sp,
            lineHeight = 17.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
internal fun JotWorldPill(
    label: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(JotColors.WorldBg)
            .padding(start = 5.dp, end = 7.dp, top = 1.dp, bottom = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.public_20px),
            contentDescription = null,
            tint = JotColors.Sky,
            modifier = Modifier.size(13.dp),
        )
        Text(
            text = label,
            color = JotColors.Sky,
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * Dotted continuation footer sitting directly beneath the rail spine:
 * - On Cover (5+ timed jots): `"2 more this week ^"` / `"Show less v"`, supporting both tap and
 *   vertical drag up/down.
 * - On Unfolded (`upcomingCount > 0`): `"2 after this week >"`, opening Vault → Upcoming.
 */
@Composable
internal fun JotTimelineTail(
    label: String,
    iconRes: Int,
    showDottedSpine: Boolean,
    unfoldedGutter: Boolean,
    onClick: () -> Unit,
    onVerticalSwipe: ((expandUp: Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val gutterWidth = if (unfoldedGutter) UNFOLDED_GUTTER_WIDTH else COVER_GUTTER_WIDTH
    val dragModifier = if (onVerticalSwipe != null) {
        Modifier.pointerInput(onVerticalSwipe) {
            var totalDrag = 0f
            detectVerticalDragGestures(
                onDragStart = { totalDrag = 0f },
                onVerticalDrag = { _, dragAmount -> totalDrag += dragAmount },
                onDragEnd = {
                    if (totalDrag < -20f) onVerticalSwipe(true)
                    else if (totalDrag > 20f) onVerticalSwipe(false)
                },
            )
        }
    } else {
        Modifier
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 38.dp)
            .then(dragModifier)
            .clickable(role = Role.Button, onClick = onClick)
            .drawBehind {
                if (!showDottedSpine) return@drawBehind
                val x = gutterWidth.toPx() + (NODE_COL_WIDTH.toPx() / 2f)
                drawLine(
                    color = JotColors.RailDotted,
                    start = Offset(x, 2.dp.toPx()),
                    end = Offset(x, 24.dp.toPx()),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(
                        intervals = floatArrayOf(2.dp.toPx(), 4.dp.toPx()),
                        phase = 0f,
                    ),
                )
            }
            .padding(
                start = gutterWidth + NODE_COL_WIDTH + 2.dp,
                end = 14.dp,
                top = 4.dp,
                bottom = 4.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = JotColors.InkMuted,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = JotColors.InkMuted,
            modifier = Modifier.size(18.dp),
        )
    }
}

/**
 * Stable left-page placeholder shown on Unfolded when the user completes/clears the last timed
 * jot mid-session, preventing the right-hand untimed page from jumping sideways.
 */
@Composable
internal fun JotEmptyTimelineHoldCard(
    upcomingCount: Int,
    onOpenUpcoming: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.BottomStart,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 54.dp)
                .jotGlass(JotShapes.Panel)
                .then(
                    if (upcomingCount > 0) {
                        Modifier.clickable(role = Role.Button, onClick = onOpenUpcoming)
                    } else {
                        Modifier
                    }
                )
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.notifications_24px),
                contentDescription = null,
                tint = JotColors.InkFaint,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = "Nothing scheduled this week",
                color = JotColors.InkMuted,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            if (upcomingCount > 0) {
                Text(
                    text = "$upcomingCount later",
                    color = JotColors.Sky,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}
