package de.mm20.launcher2.ui.launcher.jot

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.modifier.consumeHorizontalScrolling

private const val TYPE_SECTION = 0
private const val TYPE_ACTIVE = 1
private const val TYPE_DONE_HEADER = 2
private const val TYPE_COMPLETED = 3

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
        modifier = modifier.fadeTopEdge(state),
        reverseLayout = true,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.Bottom),
        contentPadding = PaddingValues(top = 12.dp, bottom = 8.dp),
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

/** Rows scrolling up towards the clock dissolve instead of being cut off in a hard line. */
private fun Modifier.fadeTopEdge(state: LazyListState): Modifier = this
    .graphicsLayer {
        compositingStrategy = if (state.canScrollForward) {
            CompositingStrategy.Offscreen
        } else {
            CompositingStrategy.Auto
        }
    }
    .drawWithCache {
        val fade = 20.dp.toPx()
        val brush = Brush.verticalGradient(
            colors = listOf(Color.Transparent, Color.Black),
            startY = 0f,
            endY = fade,
        )
        onDrawWithContent {
            drawContent()
            if (state.canScrollForward) {
                drawRect(
                    brush = brush,
                    size = Size(size.width, fade),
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

    Column(
        modifier = modifier
            .fillMaxWidth()
            .jotGlass(shape),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .combinedClickable(
                    onClickLabel = "Edit",
                    onLongClickLabel = if (task.pinned) "Unpin" else "Pin to top",
                    onLongClick = { controller.togglePin(task) },
                    onClick = { controller.edit(task) },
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
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = task.text,
                    color = if (completing) JotColors.InkFaint else JotColors.Ink,
                    fontSize = 16.sp,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.Medium,
                    textDecoration = if (completing) TextDecoration.LineThrough else null,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                if (dueAt != null) {
                    val meta = remember(
                        dueAt,
                        nowMillis,
                        twentyFourHours,
                        task.sourceCity,
                        task.sourceZoneId,
                    ) {
                        JotTimeParser.formatDueSummary(
                            targetMillis = dueAt,
                            nowMillis = nowMillis,
                            twentyFourHours = twentyFourHours,
                            sourceCity = task.sourceCity,
                            sourceZoneId = task.sourceZoneId,
                        )
                    }
                    Text(
                        text = meta,
                        color = tint,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (task.pinned) {
                Icon(
                    painter = painterResource(R.drawable.star_20px_filled),
                    contentDescription = "Pinned",
                    tint = JotColors.Nudge.copy(alpha = 0.85f),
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

/**
 * One tap on a preset schedules the jot. The alarm switch applies at once to a jot that already
 * has a time, and otherwise to whichever preset is tapped next.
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .consumeHorizontalScrolling()
            .horizontalScroll(rememberScrollState())
            .padding(start = 12.dp, end = 12.dp, bottom = 6.dp),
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
        JotQuickTime.entries.forEach { preset ->
            JotChip(
                label = preset.label,
                onClick = { controller.schedule(task, preset, alarm) },
            )
        }
        JotChip(
            label = "Pick time",
            icon = R.drawable.schedule_24px,
            onClick = { controller.requestTimePick(task, alarm) },
        )
        if (worldClockAvailable) {
            JotChip(
                label = "World time",
                icon = R.drawable.public_20px,
                onClick = { controller.requestWorldTimePick(task, alarm) },
            )
        }
        if (task.dueAt != null) {
            JotChip(
                label = "Clear",
                icon = R.drawable.close_20px,
                onClick = { controller.clearSchedule(task) },
            )
        }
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
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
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
