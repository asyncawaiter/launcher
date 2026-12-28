package de.mm20.launcher2.ui.launcher.jot

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.ui.R
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private val PLACEMENT_SPEC = spring(
    stiffness = Spring.StiffnessMediumLow,
    visibilityThreshold = IntOffset.VisibilityThreshold,
)

private const val TYPE_SUB_HEADER = 0
private const val TYPE_ACTIVE = 1
private const val TYPE_DONE_HEADER = 2
private const val TYPE_COMPLETED = 3

private val SWIPE_ACTION_WIDTH = 58.dp
private val SWIPE_REVEAL_WIDTH = SWIPE_ACTION_WIDTH * 2 // 116dp overlay tray
private val SWIPE_PIN_THRESHOLD = 72.dp
private val SWIPE_MAX_RIGHT = 112.dp
private val SWIPE_TRAY_SHAPE = RoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp)

internal enum class JotSwipeEnd { Rest, Pin, Tray }

/**
 * Where a row goes when let go at [offset] (dp, right is positive) moving at [velocity] (dp/s).
 * A flick settles the way it is heading, but a stray one near the start never pins.
 */
internal fun jotSwipeEnd(offset: Float, velocity: Float): JotSwipeEnd {
    val flick = 400f
    return when {
        offset > 0f && velocity > -flick &&
            (offset >= SWIPE_PIN_THRESHOLD.value || (offset >= 32f && velocity >= flick)) -> JotSwipeEnd.Pin
        offset < 0f && velocity < flick && (offset <= -52f || velocity <= -flick) -> JotSwipeEnd.Tray
        else -> JotSwipeEnd.Rest
    }
}

/**
 * Unified untimed glass slab for Direction C (used on both Cover's upper card and Unfolded's right
 * page).
 *
 * - Pinned untimed jots stay fixed at the top in an amber card of their own.
 * - Below it sits a fixed live section header (`Today 8` + `5 above ^` when rows scroll
 *   above the viewport) and a bottom-anchored scrollable list of compact `44dp` rows with snap
 *   fling so rows rest on whole-row boundaries.
 * - When [brief] is true (Cover while the timeline is expanded), the fixed pins remain and the
 *   rest folds into a single clickable count strip.
 */
@Composable
internal fun JotUntimedPane(
    model: JotBoardModel,
    listState: LazyListState,
    pinScrollState: ScrollState,
    showDone: Boolean,
    brief: Boolean,
    controller: JotBoardController,
    onCollapseTimeline: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val reorder = remember(controller, listState) {
        JotReorderState(
            scope = scope,
            onPickUp = controller::beginReorder,
            onSwap = {
                controller.reorderStep()
                // The list would otherwise scroll along with the row at its edge.
                listState.requestScrollToItem(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
            },
            onDrop = controller::reorder,
        )
    }
    // All untimed pinned jots live in ONE single Pinned block at the top (never split into a
    // second redundant "Pinned 1" section below the divider).
    val pinnedTasks = reorder.arrange(model.untimedPinned)
    val morning = reorder.arrange(model.morning)
    val today = reorder.arrange(model.today)
    val hasScrollContent = model.morning.isNotEmpty() ||
        model.today.isNotEmpty() || model.completed.isNotEmpty()

    if (pinnedTasks.isEmpty() && !hasScrollContent) return

    // Bottom-to-top rows for reverseLayout = true (so newest untimed jots rest at the bottom).
    val scrollRows = remember(morning, today, model.completed, showDone) {
        buildList<UntimedListItem> {
            var emittedSection = false
            if (model.morning.isNotEmpty()) {
                morning.forEach { add(UntimedListItem.Active(it, "Morning")) }
                emittedSection = true
            }
            if (model.today.isNotEmpty()) {
                if (emittedSection) add(UntimedListItem.SubHeader("sub_today", "Today", model.today.size))
                today.forEach { add(UntimedListItem.Active(it, "Today")) }
            }
            if (model.completed.isNotEmpty()) {
                add(UntimedListItem.DoneHeader(model.completed.size, showDone))
                if (showDone) {
                    model.completed.forEach { add(UntimedListItem.Completed(it)) }
                }
            }
        }.asReversed()
    }

    val openScrollCount = model.morning.size + model.today.size
    val primaryHeaderTitle = when {
        model.morning.isNotEmpty() -> "Morning"
        model.today.isNotEmpty() -> "Today"
        else -> null
    }
    val primaryHeaderCount = when (primaryHeaderTitle) {
        "Morning" -> model.morning.size
        "Today" -> model.today.size
        else -> 0
    }

    val reveal = controller.revealTaskId
    LaunchedEffect(reveal, scrollRows, pinnedTasks) {
        if (reveal == null) return@LaunchedEffect
        // Pinned tasks are already shown in the top Pinned block; don't disturb Today's scroll.
        if (pinnedTasks.any { it.id == reveal }) {
            controller.consumeReveal(reveal)
            return@LaunchedEffect
        }
        val index = scrollRows.indexOfFirst { it.key == reveal }
        if (index < 0) return@LaunchedEffect
        withFrameNanos { }
        val info = listState.layoutInfo
        val itemInfo = info.visibleItemsInfo.firstOrNull { it.key == reveal }
        val fullyVisible = itemInfo != null &&
            itemInfo.offset >= info.viewportStartOffset &&
            (itemInfo.offset + itemInfo.size) <= info.viewportEndOffset
        if (!fullyVisible) {
            listState.animateScrollToItem(index)
        }
        controller.consumeReveal(reveal)
    }

    // If the user taps the bell on a row near an edge, ensure the expanded quick-schedule strip is
    // brought cleanly into view.
    val expandedId = controller.expandedTaskId
    LaunchedEffect(expandedId, scrollRows) {
        if (expandedId == null) return@LaunchedEffect
        val index = scrollRows.indexOfFirst { it.key == expandedId }
        if (index < 0) return@LaunchedEffect
        withFrameNanos { }
        val info = listState.layoutInfo
        val itemInfo = info.visibleItemsInfo.firstOrNull { it.key == expandedId }
        if (itemInfo == null || itemInfo.offset < info.viewportStartOffset ||
            (itemInfo.offset + itemInfo.size) > info.viewportEndOffset
        ) {
            listState.animateScrollToItem(index)
        }
    }

    // Count how many open rows sit visually above / below the viewport in reverseLayout = true.
    val hiddenAboveCount by remember(scrollRows) {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val visible = layoutInfo.visibleItemsInfo
            if (visible.isEmpty()) return@derivedStateOf 0
            val highestVisibleIndex = visible.maxOf { it.index }
            var hidden = 0
            for (i in (highestVisibleIndex + 1) until scrollRows.size) {
                if (scrollRows[i] is UntimedListItem.Active) hidden++
            }
            hidden
        }
    }
    val hiddenBelowCount by remember(scrollRows) {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val visible = layoutInfo.visibleItemsInfo
            if (visible.isEmpty()) return@derivedStateOf 0
            val lowestVisibleIndex = visible.minOf { it.index }
            var hidden = 0
            for (i in 0 until lowestVisibleIndex) {
                if (scrollRows[i] is UntimedListItem.Active) hidden++
            }
            hidden
        }
    }

    JotSplitColumn(
        modifier = modifier
            .fillMaxWidth()
            .jotGlass(JotShapes.Panel)
            .padding(bottom = if (brief) 0.dp else 4.dp),
    ) {
        if (pinnedTasks.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = if (hasScrollContent) 4.dp else 2.dp)
                    .jotGlass(JotShapes.InsetField, color = JotColors.PinnedCard, border = JotColors.PinnedHairline)
                    .padding(top = 3.dp, bottom = 3.dp),
            ) {
                JotPaneSectionHeader(
                    title = "Pinned",
                    icon = R.drawable.keep_24px,
                    color = JotColors.SwipePinInk,
                    count = if (pinnedTasks.size > 3) pinnedTasks.size else null,
                )
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        // Pinned jots are always all shown, and what is below gives way. This only
                        // scrolls once they alone are taller than the screen.
                        .verticalScroll(
                            state = pinScrollState,
                            enabled = pinScrollState.canScrollForward || pinScrollState.canScrollBackward,
                        ),
                ) {
                    val ids = pinnedTasks.map { it.id }
                    // shortcut: dragging does not scroll this card, add it if pins outgrow the screen often
                    pinnedTasks.forEach { task ->
                        // Keyed, or swapping two rows would hand the drag over to the other one.
                        key(task.id) {
                            JotUntimedRow(
                                task = task,
                                expanded = controller.expandedTaskId == task.id,
                                swipedOpen = controller.swipedTaskId == task.id,
                                editing = controller.editDraft?.id == task.id,
                                completing = task.id in controller.completingIds,
                                controller = controller,
                                ids = ids,
                                modifier = Modifier.jotReorderable(reorder, task.id, ids),
                            )
                        }
                    }
                }
            }
        }

        if (brief) {
            if (hasScrollContent && onCollapseTimeline != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 42.dp)
                        .clickable(
                            role = Role.Button,
                            onClickLabel = "Fold timeline and show list",
                            onClick = onCollapseTimeline,
                        )
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (model.morning.isNotEmpty()) {
                        JotCountSummaryChip("Morning", model.morning.size)
                    }
                    if (model.today.isNotEmpty()) {
                        JotCountSummaryChip("Today", model.today.size)
                    }
                    if (model.completed.isNotEmpty()) {
                        JotCountSummaryChip("Done", model.completed.size)
                    }
                    Box(Modifier.weight(1f))
                    Icon(
                        painter = painterResource(R.drawable.keyboard_arrow_down_24px),
                        contentDescription = null,
                        tint = JotColors.InkMuted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            return@JotSplitColumn
        }
        if (scrollRows.isEmpty()) return@JotSplitColumn

        Column(modifier = Modifier.layoutId(JotSplit.First)) {
            if (openScrollCount > 0 && primaryHeaderTitle != null) {
                JotPaneSectionHeader(
                    title = primaryHeaderTitle,
                    count = primaryHeaderCount,
                    hiddenAboveCount = hiddenAboveCount,
                    hiddenBelowCount = hiddenBelowCount,
                    onScrollToTop = {
                        if (scrollRows.isNotEmpty()) {
                            scope.launch {
                                listState.animateScrollToItem(scrollRows.lastIndex)
                            }
                        }
                    },
                    onScrollToBottom = {
                        if (scrollRows.isNotEmpty()) {
                            scope.launch {
                                listState.animateScrollToItem(0)
                            }
                        }
                    },
                    modifier = Modifier.padding(top = if (pinnedTasks.isEmpty()) 4.dp else 2.dp),
                )
            }

            val morningIds = morning.map { it.id }
            val todayIds = today.map { it.id }
            JotReorderAutoScroll(reorder, listState)
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .fadeClippedScrollEdges(listState),
                reverseLayout = true,
                flingBehavior = rememberSnapFlingBehavior(lazyListState = listState),
                contentPadding = PaddingValues(top = 0.dp, bottom = 6.dp),
            ) {
                items(
                    items = scrollRows,
                    key = { it.key },
                    contentType = {
                        when (it) {
                            is UntimedListItem.SubHeader -> TYPE_SUB_HEADER
                            is UntimedListItem.Active -> TYPE_ACTIVE
                            is UntimedListItem.DoneHeader -> TYPE_DONE_HEADER
                            is UntimedListItem.Completed -> TYPE_COMPLETED
                        }
                    },
                ) { item ->
                    when (item) {
                        is UntimedListItem.SubHeader -> JotPaneSectionHeader(
                            title = item.title,
                            count = item.count,
                            modifier = Modifier
                                .padding(top = 6.dp)
                                .animateItem(fadeInSpec = tween(140), fadeOutSpec = tween(110)),
                        )

                        is UntimedListItem.Active -> JotUntimedRow(
                            task = item.task,
                            expanded = controller.expandedTaskId == item.task.id,
                            swipedOpen = controller.swipedTaskId == item.task.id,
                            editing = controller.editDraft?.id == item.task.id,
                            completing = item.task.id in controller.completingIds,
                            controller = controller,
                            ids = if (item.section == "Morning") morningIds else todayIds,
                            modifier = Modifier
                                .jotReorderable(
                                    reorder,
                                    item.task.id,
                                    if (item.section == "Morning") morningIds else todayIds,
                                )
                                .animateItem(
                                    fadeInSpec = tween(140),
                                    // While reordering, the rows are slid by the drag itself.
                                    placementSpec = if (reorder.draggedId != null) null else PLACEMENT_SPEC,
                                    fadeOutSpec = tween(110),
                                ),
                        )

                        is UntimedListItem.DoneHeader -> JotDoneFooterRow(
                            count = item.count,
                            expanded = item.expanded,
                            controller = controller,
                            modifier = Modifier.animateItem(
                                fadeInSpec = tween(140),
                                fadeOutSpec = tween(110),
                            ),
                        )

                        is UntimedListItem.Completed -> JotCompletedRow(
                            task = item.task,
                            controller = controller,
                            modifier = Modifier.animateItem(
                                fadeInSpec = tween(140),
                                fadeOutSpec = tween(110),
                            ),
                        )
                    }
                }
            }
        }
    }
}

private sealed interface UntimedListItem {
    val key: String

    data class SubHeader(override val key: String, val title: String, val count: Int) : UntimedListItem
    data class Active(val task: JotTask, val section: String) : UntimedListItem {
        override val key: String get() = task.id
    }
    data class DoneHeader(val count: Int, val expanded: Boolean) : UntimedListItem {
        override val key: String get() = "done_header"
    }
    data class Completed(val task: JotTask) : UntimedListItem {
        override val key: String = "done_${task.id}"
    }
}

@Composable
private fun JotCountSummaryChip(label: String, count: Int) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(
            text = label,
            color = JotColors.InkMuted,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
        )
        Text(
            text = count.toString(),
            color = JotColors.InkFaint,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun JotPaneSectionHeader(
    title: String,
    count: Int?,
    icon: Int? = null,
    color: Color = JotColors.InkMuted,
    hiddenAboveCount: Int = 0,
    hiddenBelowCount: Int = 0,
    onScrollToTop: (() -> Unit)? = null,
    onScrollToBottom: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 30.dp)
            .padding(start = 16.dp, end = 12.dp, top = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        if (icon != null) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(15.dp),
            )
        }
        Text(
            text = title,
            color = color,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
        )
        if (count != null) {
            Text(
                text = count.toString(),
                color = JotColors.InkFaint,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
            )
        }
        Box(Modifier.weight(1f))
        if (hiddenAboveCount > 0 && onScrollToTop != null) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(
                        role = Role.Button,
                        onClickLabel = "Scroll up to $hiddenAboveCount earlier jots",
                        onClick = onScrollToTop,
                    )
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = "$hiddenAboveCount above",
                    color = JotColors.Sky,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                )
                Icon(
                    painter = painterResource(R.drawable.keyboard_arrow_up_24px),
                    contentDescription = null,
                    tint = JotColors.Sky,
                    modifier = Modifier.size(15.dp),
                )
            }
        } else if (hiddenBelowCount > 0 && onScrollToBottom != null) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(
                        role = Role.Button,
                        onClickLabel = "Jump to latest jots",
                        onClick = onScrollToBottom,
                    )
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = "$hiddenBelowCount below",
                    color = JotColors.Sky,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                )
                Icon(
                    painter = painterResource(R.drawable.keyboard_arrow_down_24px),
                    contentDescription = null,
                    tint = JotColors.Sky,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}

/**
 * Dissolves the top or bottom edge of a `reverseLayout = true` [LazyColumn] ONLY when content
 * actually extends past that edge — never fades resting rows when everything fits.
 */
private fun Modifier.fadeClippedScrollEdges(state: LazyListState): Modifier = this
    .graphicsLayer {
        compositingStrategy = if (state.canScrollForward || state.canScrollBackward) {
            CompositingStrategy.Offscreen
        } else {
            CompositingStrategy.Auto
        }
    }
    .drawWithCache {
        val fade = 18.dp.toPx()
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
            // In reverseLayout = true: canScrollForward = more content above top;
            // canScrollBackward = more content below bottom.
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

/** The swipe actions, and moving within [ids], for screen readers, which cannot swipe or drag a row. */
internal fun Modifier.jotSwipeSemantics(
    task: JotTask,
    controller: JotBoardController,
    ids: List<String> = emptyList(),
): Modifier = semantics {
    val index = ids.indexOf(task.id)
    fun move(label: String, to: Int) = CustomAccessibilityAction(label) {
        controller.reorder(ids.toMutableList().apply { add(to, removeAt(index)) })
        true
    }
    customActions = listOf(
        CustomAccessibilityAction(jotPinLabel(task)) { controller.togglePin(task); true },
        CustomAccessibilityAction("Archive") { controller.archive(task); true },
        CustomAccessibilityAction("Delete") { controller.delete(task); true },
    ) + listOfNotNull(
        if (index > 0) move("Move up", index - 1) else null,
        if (index in 0 until ids.lastIndex) move("Move down", index + 1) else null,
    )
}

private fun jotPinLabel(task: JotTask): String = when {
    task.pinned -> "Unpin"
    task.hasActiveTrigger -> "Keep on home"
    else -> "Pin"
}

/**
 * Shared overlay swipe wrapper used by both untimed rows and timeline rows:
 * - Dragging right slides the row right to reveal a warm amber pin panel, which lights up once
 *   letting go would pin.
 * - Dragging left slides the `Archive` + `Delete` tray OVER the trailing edge without pushing the
 *   row title off screen. [content] receives `swipeLeftActive = true` while left-swiped so the
 *   bell or time gutter can step aside and keep the title readable.
 */
@Composable
internal fun JotSwipeRow(
    task: JotTask,
    expanded: Boolean,
    swipedOpen: Boolean,
    controller: JotBoardController,
    modifier: Modifier = Modifier,
    content: @Composable (swipeLeftActive: Boolean) -> Unit,
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val revealPx = with(density) { SWIPE_REVEAL_WIDTH.toPx() }
    val pinPx = with(density) { SWIPE_PIN_THRESHOLD.toPx() }
    val maxRightPx = with(density) { SWIPE_MAX_RIGHT.toPx() }

    // Only read in layout and draw, or through derived state, so a drag does not recompose the row.
    val offsetX = remember(task.id) { mutableFloatStateOf(if (swipedOpen) -revealPx else 0f) }
    val settling = remember(task.id) { mutableStateOf<Job?>(null) }
    val dragging = remember(task.id) { mutableStateOf(false) }
    val currentTask by rememberUpdatedState(task)
    val currentExpanded by rememberUpdatedState(expanded)
    val currentSwipedOpen by rememberUpdatedState(swipedOpen)

    fun settle(open: Boolean, velocity: Float = 0f) {
        settling.value?.cancel()
        val from = offsetX.floatValue
        val target = if (open) -revealPx else 0f
        settling.value = scope.launch {
            animate(from, target, velocity, spring(stiffness = Spring.StiffnessMediumLow)) { value, _ ->
                // A fast release must not overshoot into the panel on the other side.
                offsetX.floatValue = if (from > 0f) value.coerceIn(0f, maxRightPx) else value.coerceIn(-revealPx, 0f)
            }
        }
    }

    // For rows opened or closed from elsewhere. A drag settles itself first, with its own speed.
    var settledOpen by remember(task.id) { mutableStateOf(swipedOpen) }
    LaunchedEffect(swipedOpen) {
        if (swipedOpen != settledOpen) {
            settledOpen = swipedOpen
            settle(swipedOpen)
        }
    }

    val leftActive by remember(task.id, density) {
        derivedStateOf { offsetX.floatValue < with(density) { -8.dp.toPx() } }
    }
    val showPin by remember(task.id) { derivedStateOf { offsetX.floatValue > 0.5f } }
    val showTray by remember(task.id) { derivedStateOf { offsetX.floatValue < -0.5f } }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds()
            // The detector below leaves events without sideways movement alone, and one of those is
            // enough for the home pager to take over. While a row is dragged it owns every event.
            .pointerInput(task.id) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (dragging.value) event.changes.forEach { it.consume() }
                    }
                }
            }
            .pointerInput(task.id, density) {
                val velocity = VelocityTracker()
                var armed = JotSwipeEnd.Rest
                var fromOpen = false
                detectHorizontalDragGestures(
                    onDragStart = {
                        dragging.value = true
                        settling.value?.cancel()
                        velocity.resetTracking()
                        fromOpen = offsetX.floatValue < 0f
                        armed = jotSwipeEnd(offsetX.floatValue.toDp().value, 0f)
                        if (controller.swipedTaskId != null && controller.swipedTaskId != currentTask.id) {
                            controller.closeSwipe()
                        }
                        if (currentExpanded) controller.toggleQuickSchedule(currentTask)
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        velocity.addPointerInputChange(change)
                        val current = offsetX.floatValue
                        val delta = if (current > pinPx) dragAmount * 0.35f else dragAmount
                        // Closing the tray stops at rest: one gesture never closes it and pins.
                        val next = (current + delta).coerceIn(-revealPx, if (fromOpen) 0f else maxRightPx)
                        offsetX.floatValue = next
                        val end = jotSwipeEnd(next.toDp().value, 0f)
                        if (end != armed) {
                            armed = end
                            if (end != JotSwipeEnd.Rest) {
                                haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                            }
                        }
                    },
                    onDragEnd = {
                        dragging.value = false
                        val speed = velocity.calculateVelocity().x
                        val end = jotSwipeEnd(offsetX.floatValue.toDp().value, speed.toDp().value)
                        val open = end == JotSwipeEnd.Tray
                        settledOpen = open
                        settle(open, speed)
                        when {
                            open -> controller.openSwipe(currentTask.id)
                            currentSwipedOpen -> controller.closeSwipe()
                        }
                        if (end == JotSwipeEnd.Pin) controller.togglePin(currentTask)
                    },
                    // The system took the gesture (back, for one), so nothing was chosen.
                    onDragCancel = {
                        dragging.value = false
                        settle(currentSwipedOpen)
                    },
                )
            },
    ) {
        if (showPin) JotSwipePinPanel(label = jotPinLabel(task), offset = { offsetX.floatValue }, thresholdPx = pinPx)

        // Foreground shifts ONLY on right drag; on left drag it stays put while the tray slides in.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(offsetX.floatValue.coerceAtLeast(0f).roundToInt(), 0) },
        ) {
            content(swipedOpen || leftActive)
        }

        if (showTray) {
            Box(modifier = Modifier.matchParentSize()) {
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .width(SWIPE_REVEAL_WIDTH)
                        .fillMaxHeight()
                        .offset { IntOffset((revealPx + offsetX.floatValue).roundToInt(), 0) }
                        .clip(SWIPE_TRAY_SHAPE),
                ) {
                    JotSwipeAction(
                        icon = R.drawable.archive_24px,
                        label = "Archive",
                        ink = JotColors.SwipeArchiveInk,
                        background = JotColors.SwipeArchiveBg,
                        onClick = { controller.archive(currentTask) },
                    )
                    JotSwipeAction(
                        icon = R.drawable.delete_24px,
                        label = "Delete",
                        ink = JotColors.SwipeDeleteInk,
                        background = JotColors.SwipeDeleteBg,
                        onClick = { controller.delete(currentTask) },
                    )
                }
            }
        }
    }
}

/** Fills the gap a right drag opens. Inverts to solid amber once letting go would pin. */
@Composable
private fun BoxScope.JotSwipePinPanel(label: String, offset: () -> Float, thresholdPx: Float) {
    val armed by remember(thresholdPx) { derivedStateOf { offset() >= thresholdPx } }
    val background by animateColorAsState(if (armed) JotColors.SwipePinInk else JotColors.SwipePinBg, tween(120))
    val ink by animateColorAsState(if (armed) JotColors.SwipePinBg else JotColors.SwipePinInk, tween(120))
    Box(
        modifier = Modifier
            .matchParentSize()
            .drawWithContent {
                clipRect(right = offset()) {
                    drawRect(background)
                    this@drawWithContent.drawContent()
                }
            },
    ) {
        Column(
            modifier = Modifier
                .width(SWIPE_PIN_THRESHOLD)
                .fillMaxHeight()
                .padding(horizontal = 8.dp)
                .graphicsLayer { alpha = (offset() / thresholdPx).coerceIn(0f, 1f) },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.keep_24px),
                contentDescription = null,
                tint = ink,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label,
                color = ink,
                fontSize = 11.sp,
                lineHeight = 13.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 2,
            )
        }
    }
}

@Composable
private fun RowScope.JotSwipeAction(icon: Int, label: String, ink: Color, background: Color, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .background(background)
            .clickable(role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = ink,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = label,
            color = ink,
            fontSize = 11.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun JotUntimedRow(
    task: JotTask,
    expanded: Boolean,
    swipedOpen: Boolean,
    editing: Boolean,
    completing: Boolean,
    controller: JotBoardController,
    ids: List<String>,
    modifier: Modifier = Modifier,
) {
    val rowBg = when {
        editing -> Modifier.background(JotColors.EditingHighlight)
        expanded -> Modifier.background(JotColors.ActiveRowHighlight)
        else -> Modifier
    }

    JotSwipeRow(
        task = task,
        expanded = expanded,
        swipedOpen = swipedOpen,
        controller = controller,
        modifier = modifier.then(rowBg),
    ) { swipeLeftActive ->
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .jotSwipeSemantics(task, controller, ids)
                    .clickable(
                        onClickLabel = if (swipedOpen) "Close actions" else "Edit",
                        onClick = {
                            if (swipedOpen) {
                                controller.closeSwipe()
                            } else {
                                controller.edit(task, fromTimed = false)
                            }
                        },
                    )
                    .padding(end = if (swipeLeftActive) 118.dp else 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 46.dp, height = 44.dp)
                        .clip(CircleShape)
                        .clickable(
                            role = Role.Checkbox,
                            onClickLabel = "Mark done",
                            onClick = { controller.complete(task) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (completing) {
                        Icon(
                            painter = painterResource(R.drawable.check_circle_24px_filled),
                            contentDescription = null,
                            tint = JotColors.Done,
                            modifier = Modifier.size(21.dp),
                        )
                    } else {
                        Canvas(modifier = Modifier.size(20.dp)) {
                            drawCircle(
                                color = if (task.pinned) {
                                    JotColors.SwipePinInk.copy(alpha = 0.8f)
                                } else {
                                    Color.White.copy(alpha = 0.62f)
                                },
                                radius = size.minDimension / 2f - 1.dp.toPx(),
                                style = Stroke(width = 1.8.dp.toPx()),
                            )
                        }
                    }
                }

                Text(
                    text = task.text,
                    color = if (completing) JotColors.InkFaint else JotColors.Ink,
                    fontSize = 14.5.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.Medium,
                    textDecoration = if (completing) TextDecoration.LineThrough else null,
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 10.dp, bottom = 10.dp, end = 6.dp),
                )

                if (!swipeLeftActive) {
                    JotDetailMarks(task)
                    Box(
                        modifier = Modifier
                            .size(width = 46.dp, height = 44.dp)
                            .clip(CircleShape)
                            .clickable(
                                role = Role.Button,
                                onClickLabel = "Add reminder",
                                onClick = { controller.toggleQuickSchedule(task) },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.notifications_24px),
                            contentDescription = null,
                            tint = if (expanded) JotColors.Ink else JotColors.InkFaint,
                            modifier = Modifier.size(18.dp),
                        )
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

/** All a row shows of what is inside: a glyph for a note, `2/4` for a checklist. */
@Composable
internal fun JotDetailMarks(task: JotTask, modifier: Modifier = Modifier, color: Color = JotColors.InkMuted) {
    if (task.note == null && task.checklist.isEmpty()) return
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (task.note != null) {
            Icon(
                painter = painterResource(R.drawable.notes_24px),
                contentDescription = "Has a note",
                tint = color,
                modifier = Modifier.size(15.dp),
            )
        }
        if (task.checklist.isNotEmpty()) {
            val done = task.checklist.count { it.done }
            val total = task.checklist.size
            Text(
                text = "$done/$total",
                color = color,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.semantics { contentDescription = "$done of $total items done" },
            )
        }
    }
}

/**
 * Two-row quick schedule strip with zero horizontal scrolling and a clear Nudge / Alarm toggle:
 * - Row 1: `15 min` · `30 min` · `1 hour` · `Pick time`
 * - Row 2: `[ Nudge | Alarm ]` · `World clock` (if installed) · `Clear` (if timed)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun JotQuickScheduleStrip(
    task: JotTask,
    controller: JotBoardController,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val worldClockAvailable = remember(context) {
        JotWorldClockBridge.isZoneboardPickerAvailable(context)
    }
    var alarm by remember(task.id, task.alertTier) {
        mutableStateOf(task.alertTier == JotAlertTier.Alarm)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        // Row 1: quick durations + Pick time
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            JotQuickTime.entries.forEach { preset ->
                JotCompactPillButton(
                    label = preset.label,
                    onClick = { controller.schedule(task, preset, alarm) },
                    modifier = Modifier.weight(1f),
                )
            }
            JotCompactPillButton(
                label = "Pick time",
                onClick = { controller.requestSchedule(task, alarm) },
                modifier = Modifier.weight(1.25f),
            )
        }

        // Row 2: [ Nudge | Alarm ] switch + World clock + Clear (wraps cleanly if ever needed)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            JotNudgeAlarmSwitch(
                isAlarm = alarm,
                onSelect = { nextAlarm ->
                    alarm = nextAlarm
                    controller.setAlarm(task, nextAlarm)
                },
            )
            if (worldClockAvailable) {
                JotCompactPillButton(
                    label = "World clock",
                    icon = R.drawable.public_20px,
                    onClick = { controller.requestWorldTimePick(task, alarm) },
                )
            }
            if (task.dueAt != null) {
                JotCompactPillButton(
                    label = "Clear",
                    onClick = { controller.clearSchedule(task) },
                )
            }
        }
    }
}

@Composable
internal fun JotNudgeAlarmSwitch(
    isAlarm: Boolean,
    onSelect: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .height(40.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.07f))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .fillMaxHeight()
                .clip(CircleShape)
                .background(if (!isAlarm) JotColors.NudgeBg else Color.Transparent)
                .clickable(role = Role.RadioButton) { onSelect(false) }
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.notifications_24px),
                contentDescription = null,
                tint = if (!isAlarm) JotColors.Nudge else JotColors.InkMuted,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = "Nudge",
                color = if (!isAlarm) JotColors.Nudge else JotColors.InkMuted,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
            )
        }
        Row(
            modifier = Modifier
                .fillMaxHeight()
                .clip(CircleShape)
                .background(if (isAlarm) JotColors.AlarmBadgeBg else Color.Transparent)
                .clickable(role = Role.RadioButton) { onSelect(true) }
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.alarm_24px),
                contentDescription = null,
                tint = if (isAlarm) JotColors.AlarmBadgeText else JotColors.InkMuted,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = "Alarm",
                color = if (isAlarm) JotColors.AlarmBadgeText else JotColors.InkMuted,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
internal fun JotCompactPillButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: Int? = null,
    selected: Boolean = false,
    accent: Color = JotColors.Nudge,
    containerColor: Color? = null,
    contentColor: Color? = null,
) {
    val bg = containerColor ?: if (selected) accent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.12f)
    val fg = contentColor ?: if (selected) accent else JotColors.Ink.copy(alpha = 0.92f)
    Row(
        modifier = modifier
            .height(34.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(15.dp),
            )
        }
        Text(
            text = label,
            color = fg,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun JotDoneFooterRow(
    count: Int,
    expanded: Boolean,
    controller: JotBoardController,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 36.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable(
                    role = Role.Button,
                    onClickLabel = if (expanded) "Hide done" else "Show done",
                    onClick = controller::toggleShowDone,
                )
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "Done",
                color = JotColors.InkMuted,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
            )
            Text(
                text = count.toString(),
                color = JotColors.InkFaint,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
            )
            Icon(
                painter = painterResource(
                    if (expanded) R.drawable.keyboard_arrow_up_24px else R.drawable.keyboard_arrow_down_24px
                ),
                contentDescription = null,
                tint = JotColors.InkMuted,
                modifier = Modifier.size(16.dp),
            )
        }
        Box(Modifier.weight(1f))
        if (expanded) {
            Text(
                text = "Clear",
                color = JotColors.Sky,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(role = Role.Button, onClick = controller::clearDone)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun JotCompletedRow(
    task: JotTask,
    controller: JotBoardController,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 42.dp)
            .padding(end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(width = 46.dp, height = 42.dp)
                .clip(CircleShape)
                .clickable(
                    role = Role.Button,
                    onClickLabel = "Mark not done",
                    onClick = { controller.restore(task) },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.check_circle_24px_filled),
                contentDescription = null,
                tint = JotColors.Done.copy(alpha = 0.85f),
                modifier = Modifier.size(20.dp),
            )
        }
        Text(
            text = task.text,
            color = JotColors.InkMuted,
            fontSize = 14.5.sp,
            lineHeight = 19.sp,
            textDecoration = TextDecoration.LineThrough,
            modifier = Modifier
                .weight(1f)
                .clickable(onClickLabel = "Open", onClick = { controller.edit(task, fromTimed = false) })
                .padding(top = 8.dp, bottom = 8.dp, end = 6.dp),
        )
        JotDetailMarks(task)
        Box(
            modifier = Modifier
                .size(width = 46.dp, height = 42.dp)
                .clip(CircleShape)
                .clickable(
                    role = Role.Button,
                    onClickLabel = "Delete",
                    onClick = { controller.delete(task) },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.delete_24px),
                contentDescription = null,
                tint = JotColors.InkFaint,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
