package de.mm20.launcher2.ui.launcher.search.common.grid

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import de.mm20.launcher2.search.SavableSearchable
import de.mm20.launcher2.ui.ktx.withCorners
import de.mm20.launcher2.ui.launcher.search.deck.LocalSearchGlass
import de.mm20.launcher2.ui.launcher.search.deck.glassSlice
import de.mm20.launcher2.ui.theme.transparency.transparency
import kotlin.math.ceil

/**
 * In Search, the rim of the glass card this slice of a grid belongs to. Rows of icons need no
 * hairline between them, so only the rim is drawn. Nothing at all outside Search.
 */
@Composable
private fun Modifier.gridSlice(shape: Shape, topIsEdge: Boolean, bottomIsEdge: Boolean): Modifier {
    val glass = LocalSearchGlass.current ?: return this
    return glassSlice(glass = glass, shape = shape, topIsEdge = topIsEdge, bottomIsEdge = bottomIsEdge, hairline = false)
}

fun <T : SavableSearchable> LazyListScope.GridResults(
    key: String,
    items: List<T>,
    itemContent: @Composable (T) -> Unit,
    before: @Composable (() -> Unit)? = null,
    after: @Composable (() -> Unit)? = null,
    columns: Int,
    reverse: Boolean = false,
) {
    if (before != null) {
        item(
            key = "$key-before",
            contentType = { "$key-before" },
        ) {
            val isTop = !reverse || items.isEmpty() && after == null
            val isBottom = reverse || items.isEmpty() && after == null
            val shape = MaterialTheme.shapes.medium.withCorners(
                topStart = isTop,
                topEnd = isTop,
                bottomEnd = isBottom,
                bottomStart = isBottom,
            )
            Box(
                modifier = Modifier
                    .padding(
                        top = if (reverse && isTop) 8.dp else 0.dp,
                        bottom = if (!reverse && isBottom) 8.dp else 0.dp,
                    )
                    .background(
                        MaterialTheme.colorScheme.surface.copy(alpha = MaterialTheme.transparency.surface),
                        shape,
                    )
                    .gridSlice(shape, topIsEdge = isTop, bottomIsEdge = isBottom)
            ) {
                before()
            }
        }
    }

    val rows = ceil(items.size / columns.toFloat()).toInt()
    items(
        rows,
        key = {
            "$key-$it"
        },
        contentType = { key }
    ) {

        val isFirst = it == 0 && before == null
        val isLast = it == rows - 1 && after == null
        val isTopRow = if (reverse) it == rows - 1 else it == 0
        val isBottomRow = if (reverse) it == 0 else it == rows - 1
        val roundTop = isFirst && !reverse || isLast && reverse
        val roundBottom = isLast && !reverse || isFirst && reverse
        val shape = MaterialTheme.shapes.medium.withCorners(
            topStart = roundTop,
            topEnd = roundTop,
            bottomEnd = roundBottom,
            bottomStart = roundBottom,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    top = if (reverse && isLast) 8.dp else 0.dp,
                    bottom = if (!reverse && isLast) 8.dp else 0.dp,
                )
                .background(
                    MaterialTheme.colorScheme.surface.copy(alpha = MaterialTheme.transparency.surface),
                    shape,
                )
                .gridSlice(shape, topIsEdge = roundTop, bottomIsEdge = roundBottom)
                .padding(
                    top = if (isTopRow) 8.dp else 0.dp,
                    bottom = if (isBottomRow) 8.dp else 0.dp,
                    start = if (columns == 1) 0.dp else 4.dp,
                    end = if (columns == 1) 0.dp else 4.dp,
                )
        ) {
            Row {
                for (i in 0 until columns) {
                    val item = items.getOrNull(it * columns + i)
                    if (item != null) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                        ) {
                            itemContent(item)
                        }
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }

                }
            }
        }
    }

    if (after != null) {
        item(
            key = "$key-after",
            contentType = { "$key-after" },
        ) {
            val isTop = reverse || items.isEmpty() && before == null
            val isBottom = !reverse || items.isEmpty() && before == null
            val shape = MaterialTheme.shapes.medium.withCorners(
                topStart = isTop,
                topEnd = isTop,
                bottomEnd = isBottom,
                bottomStart = isBottom,
            )
            Box(
                modifier = Modifier
                    .padding(
                        top = if (reverse) 8.dp else 0.dp,
                        bottom = if (!reverse) 8.dp else 0.dp,
                    )
                    .background(
                        MaterialTheme.colorScheme.surface.copy(alpha = MaterialTheme.transparency.surface),
                        shape,
                    )
                    .gridSlice(shape, topIsEdge = isTop, bottomIsEdge = isBottom)
            ) {
                after()
            }
        }
    }
}