package de.mm20.launcher2.ui.launcher.jot

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutIdParentData
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Layout ids for the children of a [JotSplitColumn] that give way when the height runs out. */
internal enum class JotSplit {
    /** Takes what it needs first. The only one that may hold a lazy list, which has no intrinsic height. */
    First,

    /** Gets everything [First] leaves. */
    Rest,
}

/** What [JotSplit.First] is left with at the least: a header, one whole row and the Done line. */
private val FIRST_MIN_HEIGHT = 116.dp

/** What [JotSplit.Rest] is left with at the least: about one reminder. */
private val REST_MIN_HEIGHT = 72.dp

/**
 * A column as tall as its content, up to the height it is given. Two weighted children would each
 * be held to half even if the other needed less; here neither gives anything up until the room has
 * actually run out. Children without a [JotSplit] id always keep their full height.
 */
@Composable
internal fun JotSplitColumn(
    modifier: Modifier = Modifier,
    spacing: Dp = 0.dp,
    content: @Composable () -> Unit,
) {
    Layout(content = content, modifier = modifier, measurePolicy = remember(spacing) { SplitPolicy(spacing) })
}

private class SplitPolicy(private val spacing: Dp) : MeasurePolicy {
    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val gap = spacing.roundToPx()
        var used = gap * (measurables.size - 1).coerceAtLeast(0)
        fun room() = if (constraints.hasBoundedHeight) {
            (constraints.maxHeight - used).coerceAtLeast(0)
        } else {
            Constraints.Infinity
        }

        val placeables = arrayOfNulls<Placeable>(measurables.size)
        fun measure(index: Int, maxHeight: Int) {
            placeables[index] = measurables[index].measure(loose.copy(maxHeight = maxHeight)).also { used += it.height }
        }

        measurables.forEachIndexed { index, it -> if (it.layoutId !is JotSplit) measure(index, room()) }
        val first = measurables.indexOfFirst { it.layoutId == JotSplit.First }
        val rest = measurables.indexOfFirst { it.layoutId == JotSplit.Rest }
        if (first >= 0) {
            val room = room()
            val reserved = if (rest < 0 || room == Constraints.Infinity) {
                0
            } else {
                val width = constraints.maxWidth
                // First is owed half, or more if what it may not shrink needs more than that.
                val spare = minOf(room / 2, room - measurables[first].minIntrinsicHeight(width))
                val wanted = measurables[rest].maxIntrinsicHeight(width)
                wanted.coerceAtMost(maxOf(spare, measurables[rest].minIntrinsicHeight(width))).coerceAtMost(room)
            }
            measure(first, if (room == Constraints.Infinity) room else room - reserved)
        }
        if (rest >= 0) measure(rest, room())

        return layout(constraints.maxWidth, constraints.constrainHeight(used)) {
            var y = 0
            placeables.forEach {
                it!!.placeRelative(0, y)
                y += it.height + gap
            }
        }
    }

    /** With everything that can give way at its smallest. Never asks a lazy list, which would throw. */
    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int) =
        height(measurables, width) { (if (it.splitId == JotSplit.First) FIRST_MIN_HEIGHT else REST_MIN_HEIGHT).roundToPx() }

    /** With a timeline folded, which is as much as it may ask for before others have to shrink. */
    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int) =
        height(measurables, width) {
            if (it.splitId == JotSplit.Rest) it.minIntrinsicHeight(width) else FIRST_MIN_HEIGHT.roundToPx()
        }

    private fun IntrinsicMeasureScope.height(
        measurables: List<IntrinsicMeasurable>,
        width: Int,
        flexible: (IntrinsicMeasurable) -> Int,
    ) = spacing.roundToPx() * (measurables.size - 1).coerceAtLeast(0) +
        measurables.sumOf { if (it.splitId != null) flexible(it) else it.minIntrinsicHeight(width) }

    private val IntrinsicMeasurable.splitId get() = (parentData as? LayoutIdParentData)?.layoutId as? JotSplit
}

private fun Constraints.constrainHeight(height: Int) = height.coerceIn(minHeight, maxHeight)

/**
 * The Cover timeline: every row while they all fit, otherwise the rows in [keep] and a [tail] to
 * open the rest. It only scrolls when even those outgrow the screen.
 *
 * @param folded set while measuring, for whoever needs to know which of the two is showing.
 */
@Composable
internal fun JotTimelineRail(
    tasks: List<JotTask>,
    keep: Set<String>,
    folded: MutableState<Boolean>,
    scrollState: ScrollState,
    modifier: Modifier = Modifier,
    tail: @Composable (hiddenCount: Int) -> Unit,
    row: @Composable (index: Int, task: JotTask) -> Unit,
) {
    val hiddenCount = tasks.count { it.id !in keep }
    Layout(
        content = {
            Layout(
                content = {
                    tasks.forEachIndexed { index, task ->
                        // One node per row, so rows can be told apart while measuring.
                        key(task.id) {
                            Box(Modifier.layoutId(task.id in keep)) { row(index, task) }
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    // Without anything to scroll, drags are left to the home screen.
                    .verticalScroll(
                        state = scrollState,
                        enabled = scrollState.canScrollForward || scrollState.canScrollBackward,
                    )
                    .padding(vertical = 2.dp),
                measurePolicy = remember(folded) { RailRowsPolicy(folded) },
            )
            if (hiddenCount > 0) tail(hiddenCount)
        },
        modifier = modifier,
        measurePolicy = remember(folded) { RailPolicy(folded) },
    )
}

/** Its minimum height is that of the folded rail, which is what [JotSplitColumn] asks for. */
private class RailPolicy(private val folded: MutableState<Boolean>) : MeasurePolicy {
    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val rows = measurables[0]
        val fold = measurables.size > 1 && constraints.hasBoundedHeight &&
            rows.maxIntrinsicHeight(constraints.maxWidth) > constraints.maxHeight
        if (folded.value != fold) folded.value = fold
        val loose = constraints.copy(minHeight = 0)
        val tail = if (fold) measurables[1].measure(loose) else null
        val tailHeight = tail?.height ?: 0
        val list = rows.measure(
            if (constraints.hasBoundedHeight) {
                loose.copy(maxHeight = (constraints.maxHeight - tailHeight).coerceAtLeast(0))
            } else {
                loose
            }
        )
        return layout(constraints.maxWidth, list.height + tailHeight) {
            list.place(0, 0)
            tail?.place(0, list.height)
        }
    }

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int) =
        minOf(measurables.sumOf { it.minIntrinsicHeight(width) }, measurables[0].maxIntrinsicHeight(width))

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int) =
        measurables[0].maxIntrinsicHeight(width)
}

private class RailRowsPolicy(private val folded: MutableState<Boolean>) : MeasurePolicy {
    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val shown = if (folded.value) measurables.filter { it.layoutId == true } else measurables
        val placeables = shown.map { it.measure(constraints.copy(minHeight = 0)) }
        return layout(constraints.maxWidth, placeables.sumOf { it.height }) {
            var y = 0
            placeables.forEach {
                it.place(0, y)
                y += it.height
            }
        }
    }

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int) =
        measurables.sumOf { if ((it.parentData as? LayoutIdParentData)?.layoutId == true) it.minIntrinsicHeight(width) else 0 }

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int) =
        measurables.sumOf { it.maxIntrinsicHeight(width) }
}
