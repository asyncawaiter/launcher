package de.mm20.launcher2.ui.launcher.jot

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

private val DRAGGED_SHAPE = RoundedCornerShape(12.dp)

/**
 * Moves [id] past every neighbour that [offset] covers more than half of. Returns the new order and
 * the offset from the new place. A neighbour without a height is off screen and is not passed.
 */
internal fun jotReorder(
    order: List<String>,
    id: String,
    offset: Float,
    heights: Map<String, Int>,
): Pair<List<String>, Float> {
    val next = order.toMutableList()
    var index = next.indexOf(id)
    var left = offset
    while (index >= 0 && left != 0f) {
        val step = if (left > 0f) 1 else -1
        val height = next.getOrNull(index + step)?.let { heights[it] } ?: break
        if (abs(left) <= height / 2f) break
        next[index] = next[index + step]
        index += step
        next[index] = id
        left -= step * height
    }
    return next to left
}

/**
 * Gives the jots named in [ids] that order, oldest place first, by handing out the places they
 * already hold between them. A jot added later is newer than all of them and still lands last.
 */
internal fun List<JotTask>.reordered(ids: List<String>): List<JotTask> {
    val byId = associateBy { it.id }
    val moved = ids.mapNotNull { byId[it] }
    var last = Long.MIN_VALUE
    val places = moved.map { it.sortKey }.sorted().map { maxOf(it, last + 1).also { place -> last = place } }
    val placeOf = moved.map { it.id }.zip(places).toMap()
    return map { task -> placeOf[task.id]?.let { task.copy(sortAt = it) } ?: task }
}

/** One row being dragged within its section. Orders are top to bottom, as on screen. */
@Stable
internal class JotReorderState(
    private val scope: CoroutineScope,
    private val onPickUp: () -> Unit,
    private val onSwap: () -> Unit,
    private val onDrop: (List<String>) -> Unit,
) {
    /** Also set while a dropped row still glides into place. */
    var draggedId by mutableStateOf<String?>(null)
        private set
    var held by mutableStateOf(false)
        private set

    private var order by mutableStateOf(emptyList<String>())
    private var before = emptyList<String>()
    private var offset by mutableFloatStateOf(0f)
    private var settling: Job? = null
    private val heights = HashMap<String, Int>()
    private val slides = mutableStateMapOf<String, Animatable<Float, AnimationVector1D>>()

    /** The dragged row stays with its section instead of leaving it past the first or last place. */
    val draggedOffset: Float
        get() = when (draggedId) {
            order.firstOrNull() -> if (order.size == 1) 0f else offset.coerceAtLeast(0f)
            order.lastOrNull() -> offset.coerceAtMost(0f)
            else -> offset
        }

    fun offsetOf(id: String): Float = if (id == draggedId) draggedOffset else slides[id]?.value ?: 0f

    fun setHeight(id: String, height: Int) {
        heights[id] = height
    }

    /** [tasks] as they are to be shown right now. */
    fun arrange(tasks: List<JotTask>): List<JotTask> {
        val order = order
        return if (tasks.none { it.id in order }) tasks else tasks.sortedBy { order.indexOf(it.id) }
    }

    fun pickUp(id: String, ids: List<String>): Boolean {
        if (held) return false
        settling?.cancel()
        order = ids
        before = ids
        offset = 0f
        draggedId = id
        held = true
        onPickUp()
        return true
    }

    fun moveBy(delta: Float) {
        val id = draggedId ?: return
        val (next, left) = jotReorder(order, id, offset + delta, heights)
        offset = left
        if (next == order) return
        val by = (heights[id] ?: 0).toFloat()
        next.forEachIndexed { index, other ->
            val moved = order.indexOf(other) - index
            if (other != id && moved != 0) slide(other, if (moved > 0) by else -by)
        }
        order = next
        onSwap()
    }

    fun drop() {
        if (!held) return
        held = false
        offset = draggedOffset
        if (order != before) onDrop(order)
        settling = scope.launch {
            animate(offset, 0f, animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) { value, _ -> offset = value }
            draggedId = null
            // Only now: by this time the saved order has come back from the store.
            order = emptyList()
            slides.clear()
        }
    }

    private fun slide(id: String, by: Float) {
        val animatable = slides.getOrPut(id) { Animatable(0f) }
        // Undispatched, so the row starts from its old place in the very frame that moves it.
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            animatable.snapTo(animatable.value + by)
            animatable.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
        }
    }
}

/** Long press to pick a row up, then drag it within [ids], its section from top to bottom. */
@Composable
internal fun Modifier.jotReorderable(state: JotReorderState, id: String, ids: List<String>): Modifier {
    val currentIds by rememberUpdatedState(ids)
    val dragged = state.draggedId == id
    return this
        .zIndex(if (dragged) 1f else 0f)
        .graphicsLayer {
            translationY = state.offsetOf(id)
            shadowElevation = if (dragged) 8.dp.toPx() else 0f
            shape = DRAGGED_SHAPE
        }
        .then(if (dragged) Modifier.background(JotColors.DraggedRow, DRAGGED_SHAPE) else Modifier)
        .onSizeChanged { state.setHeight(id, it.height) }
        .pointerInput(state, id) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                if (!state.pickUp(id, currentIds)) return@awaitEachGesture
                try {
                    while (true) {
                        // Taken before the row's own buttons and the swipe see it, so that letting
                        // go is not a tap and moving sideways is not a swipe.
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        state.moveBy(change.positionChangeIgnoreConsumed().y)
                        event.changes.forEach { it.consume() }
                        if (change.changedToUpIgnoreConsumed()) break
                    }
                } finally {
                    state.drop()
                }
            }
        }
}

/** Scrolls a `reverseLayout` list while its dragged row is held against the top or bottom edge. */
@Composable
internal fun JotReorderAutoScroll(state: JotReorderState, listState: LazyListState) {
    val maxStep = with(LocalDensity.current) { 10.dp.toPx() }
    LaunchedEffect(state, listState, state.held) {
        while (state.held) {
            withFrameNanos { }
            val info = listState.layoutInfo
            val item = info.visibleItemsInfo.firstOrNull { it.key == state.draggedId } ?: continue
            // Offsets count upwards from the bottom here, drags downwards.
            val bottom = item.offset - state.draggedOffset
            val above = bottom + item.size - info.viewportEndOffset
            val below = info.viewportStartOffset - bottom
            val step = when {
                above > 1f -> (above * 0.2f).coerceIn(1f, maxStep)
                below > 1f -> -(below * 0.2f).coerceIn(1f, maxStep)
                else -> continue
            }
            state.moveBy(-listState.scrollBy(step))
        }
    }
}
